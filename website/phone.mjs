// Draws the app's Today page with a mod on, as a web page. Sizes come from the app's
// layouts: fragment_workout.xml, item_exercise_card.xml, themes.xml and MainActivity.
import { readFileSync } from "node:fs";
import { colours, escape } from "./mods.mjs";

const RES = new URL("../app/src/main/", import.meta.url);
const shell = readFileSync(new URL("assets/screen.html", RES), "utf8");
const icon = name => {
  const xml = readFileSync(new URL(`res/drawable/ic_${name}.xml`, RES), "utf8");
  return `<svg viewBox="0 0 24 24"><path d="${xml.match(/pathData="([^"]+)"/)[1]}"/></svg>`;
};

export const FONTS = { default: "Roboto", condensed: "Roboto Condensed", serif: "Noto Serif", mono: "Roboto Mono", casual: "Coming Soon" };
const CORNERS = { soft: [16, 20], square: [0, 0], round: [26, 32] }; // card, headline and bar
const SPACING = { normal: [20, 10, 64], compact: [12, 4, 52], roomy: [28, 18, 80] }; // page, item, item height
const LABELS = { today: "Today", progress: "Progress", food: "Food", body: "Body", cardio: "Cardio", prs: "PRs", awards: "Awards", check: "Programme check", mods: "Mods" };
const GROUPS = { Push: "#D25A1E", Pull: "#1E64C8" };

const exercise = (id, name, group, weight, sets, reps, done = false) =>
  ({ id, name, group, weight, sets, reps, restSeconds: 90, setsDone: done ? sets : 0, done });
/** Made-up training day. The same shape as `day` in docs/MODS.md. */
const DAY = {
  date: "2026-01-14", today: "2026-01-14", title: "Push day", rest: false, streak: 4, unit: "kg",
  exercises: [exercise("a", "Bench Press", "Push", 60, 4, 6, true), exercise("b", "Overhead Press", "Push", 40, 3, 8),
    exercise("c", "Lateral Raise", "Push", 8, 4, 15), exercise("d", "Dips", "Push", 0, 3, 10)],
  week: ["done", "done", "planned", "free", "planned", "planned", "free"].map((status, i) => ({ date: `2026-01-${12 + i}`, status })),
  food: { calories: { eaten: 1480, goal: 2500 }, protein: { eaten: 92, goal: 160 }, carbs: { eaten: 150, goal: 280 }, fat: { eaten: 41, goal: 80 } }
};

function sections(mod, c) {
  const done = DAY.exercises.filter(e => e.done).length;
  const all = {
    headline: `<div class="hero"><b>${DAY.title}</b><span>${done} of ${DAY.exercises.length} done&nbsp; · &nbsp;🔥 ${DAY.streak} day streak</span><i><u></u></i></div>`,
    week: `<div class="week">${DAY.week.map((d, i) => `<div class="${d.date < DAY.today ? "past" : d.date === DAY.today ? "now" : ""}">
      ${"MTWTFSS"[i]}<b>${Number(d.date.slice(8))}</b><i style="background:${{ done: c.accent, planned: c.mutedText }[d.status] ?? "none"}"></i></div>`).join("")}</div>`,
    exercises: `<div class="list">${DAY.exercises.map(e => `<div class="row"><i style="background:${GROUPS[e.group]}"></i>
      <div><b>${e.name}</b><span>${e.weight ? e.weight + " " + DAY.unit : "Bodyweight"}&nbsp; · &nbsp;${e.sets}×${e.reps}&nbsp; · &nbsp;${e.restSeconds} s rest</span></div>
      <em class="${e.done ? "done" : ""}">${e.done ? icon("tick") : ""}</em></div>`).join("")}<span class="add">${icon("add")}</span></div>`
  };
  const order = mod.pages?.today ?? ["headline", "week", "exercises"];
  return [...new Set([...order, "exercises"])].map(id => all[id]).join("");
}

/** A mod's own screen, sealed in a frame, with the same page around it as in the app. */
function screen(html, c, mode, radius, font) {
  const theme = `color-scheme:${mode};--background:${c.background};--card:${c.card};--panel:${c.panel};--text:${c.text};--muted:${c.mutedText};
    --border:${c.border};--accent:${c.accent};--on-accent:${c.onAccent};--radius:${radius}px;--font:"${font}"`;
  const page = shell.replace("/*THEME*/", () => theme).replace("<!--MOD-->", () => html)
    + `<script>window.__app = { send() {} }; __update(${JSON.stringify(DAY)})</script>`;
  return `<iframe sandbox="allow-scripts" srcdoc="${escape(page)}"></iframe>`;
}

/** The whole phone screen, 390 by 800. */
export function phone(mod, mode) {
  const c = colours(mod, mode), s = mod.style ?? {};
  const font = FONTS[s.font ?? "default"], [radius, big] = CORNERS[s.corners ?? "soft"];
  const [page, item, height] = SPACING[s.spacing ?? "normal"];
  const full = s.bar === "full", top = s.barPosition === "top", plain = s.headline === "plain";
  const tabs = [...(mod.tabs ?? ["today", "progress", "food"]), "more"];
  const bar = `<nav>${tabs.map((id, i) => {
    const glyph = mod.icons?.[id];
    return `<div class="${i ? "" : "on"}">${glyph ? `<span class="glyph">${escape(glyph)}</span>` : icon(id)}
      ${s.barNames === "hide" ? "" : `<small>${escape(id === "more" ? "More" : mod.labels?.[id] ?? LABELS[id])}</small>`}</div>`;
  }).join("")}</nav>`;
  const today = mod.screens?.today
    ? screen(mod.screens.today, c, mode, radius, font)
    : `<main><header>WED 14 JAN ${icon("more_vert")}</header>${sections(mod, c)}</main>`;

  return `<!DOCTYPE html><html><head><meta charset="utf-8"><style>
* { box-sizing: border-box; margin: 0; }
body { width: 390px; height: 800px; display: flex; flex-direction: column; overflow: hidden; background: ${c.background}; color: ${c.text}; font: 16px/1.2 "${font}", sans-serif; }
svg { width: 24px; height: 24px; fill: currentColor; display: block; }
.status { height: 32px; padding: 0 20px; display: flex; justify-content: space-between; align-items: center; font: 500 13px Roboto; flex: none; }
.status i { width: 20px; height: 10px; border: 1.5px solid; border-radius: 3px; box-shadow: inset 12px 0 currentColor; }
iframe { border: 0; width: 100%; flex: 1; min-height: 0; }
main { flex: 1; min-height: 0; padding: 12px ${page}px 0; display: flex; flex-direction: column; }
header { height: 48px; flex: none; display: flex; justify-content: space-between; align-items: center; color: ${c.mutedText}; font-size: 12px; font-weight: 700; letter-spacing: .12em; }
.hero { margin-bottom: 16px; padding: 16px ${plain ? 0 : 18}px; border-radius: ${big}px; color: ${plain ? c.text : c.onAccent};
  background: ${plain ? "none" : s.headline === "solid" ? c.accent : `linear-gradient(45deg, ${c.accentDark}, ${c.accent})`}; }
.hero b { display: block; font-size: 30px; letter-spacing: -.02em; }
.hero span { display: block; margin-top: 4px; font-size: 13px; font-weight: 700; opacity: .8; }
.hero i { display: block; height: 6px; margin-top: 12px; border-radius: 3px; overflow: hidden; background: ${plain ? c.border : "#04140C33"}; }
.hero u { display: block; width: 25%; height: 100%; background: currentColor; border-radius: 3px; }
.week { display: flex; margin-bottom: 6px; }
.week div { flex: 1; text-align: center; font-size: 11px; color: ${c.mutedText}; }
.week b { display: grid; place-content: center; width: 34px; height: 34px; margin: 4px auto 5px; border-radius: 50%; font-size: 15px; font-weight: 400; color: ${c.text}; }
.week .past b { opacity: .55; }
.week .now b { background: ${c.accent}; color: ${c.onAccent}; font-weight: 700; }
.week i { display: block; width: 5px; height: 5px; margin: auto; border-radius: 50%; }
.list { flex: 1; position: relative; }
.row { min-height: ${height}px; padding: ${item}px 0; display: flex; align-items: center; border-bottom: 1px solid ${c.border}80; }
.row > i { width: 3px; height: 36px; margin-right: 14px; }
.row div { flex: 1; }
.row b { display: block; }
.row div span { display: block; margin-top: 2px; font-size: 13px; color: ${c.mutedText}; }
.row em { width: 26px; height: 26px; margin: 9px; border-radius: 50%; border: 2px solid ${c.border}; }
.row .done { border: 0; background: ${c.accent}; color: ${c.onAccent}; padding: 5px; }
.row .done svg { width: 16px; height: 16px; }
.add { position: absolute; right: ${20 - page}px; bottom: 20px; width: 44px; height: 44px; border-radius: 50%; display: grid; place-content: center; background: ${c.text}; color: ${c.background}; box-shadow: 0 3px 8px #0005; }
nav { flex: none; height: 64px; margin: ${full ? "0" : top ? "12px 12px 8px" : "8px 12px 12px"}; padding: 0 4px; display: flex; background: ${c.card}; border-radius: ${full ? 0 : big}px; order: ${top ? 0 : 2}; ${full ? "" : "box-shadow: 0 3px 8px #0003;"} }
nav div { flex: 1; min-width: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; color: ${c.mutedText}; }
nav svg, .glyph { width: 22px; height: 22px; }
.glyph { font: 18.7px/22px Roboto, "Noto Color Emoji"; text-align: center; white-space: nowrap; }
nav small { margin-top: 3px; font-size: 11px; }
nav .on { color: ${c.accent}; } nav .on small { font-weight: 700; }
main, iframe { order: 1; }
</style></head><body><div class="status">9:41<i></i></div>${bar}${today}</body></html>`;
}
