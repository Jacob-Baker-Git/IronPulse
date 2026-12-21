// Takes the pictures of every mod, in dark and light mode, into pictures/.
// Needs `npm install` first. Run it after adding or changing a mod.
import { readFileSync, readdirSync, rmSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { chromium } from "playwright";
import { readMods } from "./mods.mjs";
import { FONTS, phone } from "./phone.mjs";

const fonts = Object.values(FONTS).flatMap(name => [400, 700].map(weight => {
  const id = name.toLowerCase().replaceAll(" ", "-");
  try {
    const file = readFileSync(new URL(`node_modules/@fontsource/${id}/files/${id}-latin-${weight}-normal.woff2`, import.meta.url));
    return `@font-face { font-family: "${name}"; font-weight: ${weight}; src: url(data:font/woff2;base64,${file.toString("base64")}); }`;
  } catch (e) {
    if (weight === 700 && e.code === "ENOENT") return ""; // Coming Soon has no bold
    throw e;
  }
})).join("\n");

const folder = new URL("pictures/", import.meta.url);
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 390, height: 800 }, deviceScaleFactor: 2 });
// Mods come from strangers: nothing they contain may load anything.
await page.route(/^(https?|file|ftp):/, route => route.abort());
for (const old of readdirSync(folder)) rmSync(new URL(old, folder));
for (const mod of readMods(new URL("../mods/", import.meta.url)))
  for (const mode of ["dark", "light"]) {
    // A mod's own screen is allowed fonts from data: addresses only, so they go in there too
    const withFonts = mod.screens ? { ...mod, screens: { today: `<style>${fonts}</style>` + mod.screens.today } } : mod;
    await page.setContent(phone(withFonts, mode).replace("<style>", () => `<style>${fonts}\n`));
    await page.evaluate(() => document.fonts.ready);
    await page.waitForTimeout(150); // the frame inside draws itself
    await page.screenshot({ path: fileURLToPath(new URL(`${mod.id}-${mode}.png`, folder)) });
    console.log(mod.id, mode);
  }
await browser.close();
