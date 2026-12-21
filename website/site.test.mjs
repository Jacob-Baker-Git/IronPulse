import test from "node:test";
import assert from "node:assert/strict";
import { bestMode, colours, download, escape, parse, readMods } from "./mods.mjs";
import { phone } from "./phone.mjs";

const mods = readMods(new URL("../mods/", import.meta.url));
const mod = more => JSON.stringify({ format: 1, id: "ab", name: "A", ...more });

test("downloads are JSON and hold the whole mod", () => {
  for (const m of mods) {
    const { file, ...rest } = m;
    assert.deepEqual(JSON.parse(download(m)), rest);
  }
  assert.ok(JSON.parse(download(mods.find(m => m.id === "control-room"))).screens.today.includes("app.onChange"));
});

test("ids and colours that could escape into a path or a style are refused", () => {
  assert.throws(() => parse(mod({ id: "../x" })));
  assert.throws(() => parse(mod({ theme: { accent: "red;}" } })));
  assert.throws(() => parse(mod({ theme: { light: { card: "#FFF" } } })));
  assert.throws(() => parse("<p>Just a page</p>"));
});

test("a mod's words are shown as text", () => {
  assert.equal(escape(`<a href="x">'&`), "&#60;a href=&#34;x&#34;&#62;&#39;&#38;");
  const page = phone(parse(mod({ labels: { today: "<script>" } })), "dark");
  assert.ok(!page.includes("<script>"));
});

test("colours a mod leaves out are the app's own", () => {
  const c = colours(parse(mod({ theme: { accent: "#FF6FB5", dark: { card: "#111111" } } })), "dark");
  assert.deepEqual([c.card, c.background, c.onAccent, c.accentDark], ["#111111", "#0A0C10", "#04140C", "#b24d7e"]);
});

test("the front page shows each mod in the mode it's made for", () => {
  const modes = Object.fromEntries(mods.map(m => [m.id, bestMode(m)]));
  assert.equal(modes.bubblegum, "light");
  assert.equal(modes.terminal, "dark");
  assert.equal(modes["just-lift"], "dark");
});
