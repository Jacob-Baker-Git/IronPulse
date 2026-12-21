// Reads the mods in ../mods. The app's own checks (ModFile.java) run on the same files in
// CI, so this only checks what the website puts into paths and styles.
import { readFileSync, readdirSync } from "node:fs";

const SETTINGS = /<script\b[^>]*\bid=["']mod["'][^>]*>([\s\S]*?)<\/script>/i; // as in ModFile.java
const PALETTE = ["background", "card", "panel", "field", "text", "mutedText", "border"];

/** The app's own colours, for anything a mod leaves out. Same values as ModFile.java. */
const OWN = {
  dark: ["#0A0C10", "#151A22", "#1B212B", "#10141B", "#EEF1F5", "#6B7686", "#232A36"],
  light: ["#F4F5F7", "#FFFFFF", "#E0E4EA", "#E8EBF0", "#1A1E2C", "#5A6880", "#C0CAD6"]
};

export function parse(text) {
  text = text.replace(/^\uFEFF/, "");
  let mod;
  if (text.trim().startsWith("<")) {
    const found = SETTINGS.exec(text);
    if (!found) throw new Error("This web page isn't a mod: it has no settings block.");
    mod = { ...JSON.parse(found[1]), screens: { today: text } };
  } else mod = JSON.parse(text);

  if (!/^[a-z0-9][a-z0-9-]{1,59}$/.test(mod.id)) throw new Error("Bad id: " + mod.id);
  if (typeof mod.name !== "string" || !mod.name.trim()) throw new Error(mod.id + " has no name");
  const { accent, dark = {}, light = {} } = mod.theme ?? {};
  for (const colour of [accent, ...PALETTE.flatMap(k => [dark[k], light[k]])])
    if (colour != null && !/^#[0-9a-f]{6}$/i.test(colour)) throw new Error(mod.id + " has a bad colour: " + colour);
  return mod;
}

export function readMods(folder) {
  const mods = readdirSync(folder).filter(f => /\.(json|html)$/.test(f)).sort().map(file => {
    try { return { ...parse(readFileSync(new URL(file, folder), "utf8")), file }; }
    catch (e) { throw new Error(`mods/${file}: ${e.message}`); }
  });
  const ids = mods.map(m => m.id);
  const twice = ids.find((id, i) => ids.indexOf(id) !== i);
  if (twice) throw new Error("Two mods have the id " + twice);
  return mods;
}

/** What people download. Always JSON, the format the app's own "Share mod" makes: opened
 *  by accident, a screen mod's .html would run its code on the website's address. */
export function download({ file, enabled, ...mod }) { return JSON.stringify(mod, null, 2) + "\n"; }

export function colours(mod, mode) {
  const own = mod.theme?.[mode] ?? {}, accent = mod.theme?.accent ?? "#3EE08F";
  return {
    ...Object.fromEntries(PALETTE.map((k, i) => [k, own[k] ?? OWN[mode][i]])),
    accent, onAccent: readableOn(accent),
    accentDark: "#" + channels(accent).map(c => Math.floor(c * 70 / 100).toString(16).padStart(2, "0")).join("")
  };
}

/** The mode a mod is drawn for: the one it sets more colours for, or light if equal. */
export function bestMode(mod) {
  const count = mode => Object.keys(mod.theme?.[mode] ?? {}).length;
  return count("light") && count("light") >= count("dark") ? "light" : "dark";
}

/** What a mod changes, as in ModFile.contents. */
export function changes(mod) {
  const filled = x => x && Object.keys(x).length;
  return [mod.screens && "Its own Today screen", mod.theme && "Colours", filled(mod.style) && "Style", mod.tabs && "Bottom bar",
    filled(mod.labels) && "Tab names", filled(mod.icons) && "Icons", filled(mod.pages) && "Page layouts"].filter(Boolean);
}

const channels = hex => [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16));
function luminance(hex) {
  const [r, g, b] = channels(hex).map(c => (c /= 255) <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}
/** Near-black or white, whichever is easier to read on the colour. */
function readableOn(hex) {
  const contrast = other => {
    const [a, b] = [luminance(hex), luminance(other)].sort((x, y) => y - x);
    return (a + 0.05) / (b + 0.05);
  };
  return contrast("#04140C") >= contrast("#FFFFFF") ? "#04140C" : "#FFFFFF";
}

export const escape = s => String(s ?? "").replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
