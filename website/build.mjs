// Builds the website into dist/: plain files, so it can be hosted anywhere.
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { bestMode, changes, colours, download, escape, readMods } from "./mods.mjs";

const here = p => new URL(p, import.meta.url);
const site = JSON.parse(readFileSync(here("site.json"), "utf8"));
const NAME = escape(site.name);
const mods = readMods(here("../mods/"));

// The app's mark (ic_launcher_foreground.xml). The middle piece is the part you swap.
const mark = `<svg viewBox="22 33 64 42" aria-hidden="true"><path class="swap" d="M41,35 L54,51 L67,35 L69,38 V50 H67 L56.3,63.2 a3,3 0 0 1 -4.6,0 L41,50 H39 V38 z"/><path d="M25,45 h1 a2,2 0 0 1 2,2 v14 a2,2 0 0 1 -2,2 h-1 a2,2 0 0 1 -2,-2 v-14 a2,2 0 0 1 2,-2 z M33,34 h5 a3,3 0 0 1 3,3 v34 a3,3 0 0 1 -3,3 h-5 a3,3 0 0 1 -3,-3 v-34 a3,3 0 0 1 3,-3 z M70,34 h5 a3,3 0 0 1 3,3 v34 a3,3 0 0 1 -3,3 h-5 a3,3 0 0 1 -3,-3 v-34 a3,3 0 0 1 3,-3 z M82,45 h1 a2,2 0 0 1 2,2 v14 a2,2 0 0 1 -2,2 h-1 a2,2 0 0 1 -2,-2 v-14 a2,2 0 0 1 2,-2 z"/></svg>`;

const page = (up, title, description, body, script = "") => `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; script-src 'self'; form-action 'none'; base-uri 'none'">
<title>${title}</title>
<meta name="description" content="${escape(description)}">
<link rel="icon" href="${up}icon.svg">
<link rel="stylesheet" href="${up}style.css">
${script}</head>
<body>
${body}
<footer>
  <a class="logo" href="${up}index.html">${mark}${NAME}</a>
  <p>A free, open-source gym tracker for Android that you can change with mods.</p>
  <p><a href="${escape(site.guide)}">Make your own mod</a> <a href="${escape(site.source)}">Source code</a></p>
</footer>
</body>
</html>
`;
const header = up => `<header><a class="logo" href="${up}index.html">${mark}${NAME}</a>
  <nav><a href="${up}index.html#mods">Mods</a><a href="${up}index.html#add">How to add one</a></nav></header>`;
const picture = (up, mod, mode, more = "") =>
  `<img class="phone" src="${up}pictures/${mod.id}-${mode}.png" width="390" height="800" alt="The Today page with ${escape(mod.name)} on, in ${mode} mode"${more}>`;
/** The mod's accent colour, or the app's dark grey for mods that leave colours alone. */
const field = mod => {
  const c = colours(mod, "dark");
  return mod.theme?.accent ? `--field:${c.accent};--on-field:${c.onAccent}` : `--field:${c.border};--on-field:${c.text}`;
};
const kind = mod => mod.screens ? "screen" : "restyle";
const KINDS = { restyle: "Restyle", screen: "New Today screen" };

const card = mod => `<li data-kind="${kind(mod)}" data-words="${escape([mod.name, mod.author, mod.description, ...changes(mod)].join(" ").toLowerCase())}">
  <a href="mods/${mod.id}.html">
    <div class="window" style="${field(mod)}">${picture("", mod, bestMode(mod), ' loading="lazy"')}</div>
    <h3>${escape(mod.name)}</h3>
    <p>${escape(mod.description)}</p>
    <p class="quiet">${KINDS[kind(mod)]}${mod.author ? ", by " + escape(mod.author) : ""}</p>
  </a>
</li>`;

const steps = `<ol class="steps">
  <li><b>Download the mod</b><span>Do this on your phone. It's one small file.</span></li>
  <li><b>Open the app</b><span>Tap •••, then Mods.</span></li>
  <li><b>Tap Add a mod</b><span>Pick the file you downloaded.</span></li>
</ol>
<p class="quiet">Changed your mind? Switch it off on the Mods page, or hold the app's icon on your home screen and tap <b>Turn off all mods</b>.</p>`;

const count = k => mods.filter(m => kind(m) === k).length;
const hero = ["terminal", "bubblegum", "control-room"].map(id => mods.find(m => m.id === id)).filter(Boolean);
const index = page("", `${NAME} mods`, "Browse and download mods that change how your gym tracker looks.", `<div class="hero">
${header("")}
<div class="opening">
  <div>
    <h1>Make your gym tracker look the way you like</h1>
    <p>Mods change the colours, the layout, or the whole Today page. They're free, and you don't need an account.</p>
    <a class="button" href="#mods">Browse mods</a>
    <p class="note">${NAME} is an Android app. It isn't on Google Play yet, but you can <a href="${escape(site.source)}">build it from the source code</a>.</p>
  </div>
  <div class="fan" aria-hidden="true">${hero.map(m => picture("", m, bestMode(m)).replace(/alt="[^"]*"/, 'alt=""')).join("")}</div>
</div>
</div>
<main>
<section id="mods">
  <h2>Mods</h2>
  <div class="tools" hidden>
    <input type="search" id="search" placeholder="Search mods" aria-label="Search mods">
    <div role="group" aria-label="Kind of mod">
      <button data-kind="" aria-pressed="true">All ${mods.length}</button>
      <button data-kind="restyle" aria-pressed="false">Restyles ${count("restyle")}</button>
      <button data-kind="screen" aria-pressed="false">New Today screens ${count("screen")}</button>
    </div>
  </div>
  <ul class="grid">${mods.map(card).join("\n")}</ul>
  <p id="none" role="status" hidden>No mods match. Try another word, or choose All.</p>
</section>
<section id="add">
  <h2>How to add a mod</h2>
  ${steps}
</section>
</main>`, `<script src="browse.js" defer></script>\n`);

const detail = mod => {
  const best = bestMode(mod), other = best === "dark" ? "light" : "dark";
  return page("../", `${escape(mod.name)} – ${NAME} mods`, mod.description ?? mod.name, `<div class="hero" style="${field(mod)}">
${header("../")}
<div class="opening">
  <div>
    <h1>${escape(mod.name)}</h1>
    <p>${escape(mod.description)}</p>
    <a class="button" href="../downloads/${mod.id}.json" download="${mod.id}.json">Download mod</a>
    <p class="note">${[mod.author && "By " + escape(mod.author), mod.version && "version " + escape(mod.version),
      Math.max(1, Math.round(Buffer.byteLength(download(mod)) / 1024)) + " KB"].filter(Boolean).join(", ")}</p>
  </div>
  <div class="pair">
    ${[best, other].map(mode => `<figure>${picture("../", mod, mode)}<figcaption>${mode === "dark" ? "Dark" : "Light"} mode</figcaption></figure>`).join("")}
  </div>
</div>
</div>
<main>
<div class="columns">
<section>
  <h2>What it changes</h2>
  <ul class="changes">${changes(mod).map(c => `<li>${c}</li>`).join("")}</ul>
  ${mod.theme ? `<p>Its colours need Android 11 or newer.${changes(mod).length > 1 ? " Everything else works on older phones too." : ""}</p>` : ""}
  <p>${mod.screens ? "This mod contains code. The app runs it sealed off, so it can't go online or send your data anywhere."
      : "This mod contains no code, only settings. It can't go online or send your data anywhere."}</p>
  <p class="quiet">The pictures are drawn from the mod's file with a made-up workout. Fonts and emoji may look a little different on your phone.</p>
</section>
<section>
  <h2>How to add it</h2>
  ${steps}
</section>
</div>
<p><a href="../index.html#mods">See all mods</a></p>
</main>`);
};

const missing = mods.flatMap(m => ["dark", "light"].map(mode => `pictures/${m.id}-${mode}.png`)).filter(p => !existsSync(here(p)));
if (missing.length) throw new Error("Missing " + missing.join(", ") + ". Run: npm run pictures");

rmSync(here("dist/"), { recursive: true, force: true });
for (const f of ["mods/", "downloads/"]) mkdirSync(here("dist/" + f), { recursive: true });
for (const f of ["pictures", "fonts", "style.css", "browse.js", "icon.svg"]) cpSync(here(f), here("dist/" + f), { recursive: true });
writeFileSync(here("dist/index.html"), index);
for (const mod of mods) {
  writeFileSync(here(`dist/mods/${mod.id}.html`), detail(mod));
  writeFileSync(here(`dist/downloads/${mod.id}.json`), download(mod));
}
console.log(`Built ${mods.length} mods. Open website/dist/index.html in a browser.`);
