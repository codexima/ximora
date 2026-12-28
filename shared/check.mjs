// The web and app colors must match colors.json, and the drawings must match draw.mjs. Run: node shared/check.mjs
import { existsSync, readFileSync, readdirSync } from "node:fs";
import assert from "node:assert/strict";
import { files } from "./draw.mjs";
const read = (p) => readFileSync(new URL(p, import.meta.url), "utf8"), colors = JSON.parse(read("colors.json"));
const css = read("../web/src/styles.css"), kt = read("../android/app/src/main/kotlin/ximora/app/ui/Theme.kt");
const IN_CSS = JSON.parse(read("css-names.json"));
const full = (h) => (h.length === 4 ? `#${[...h.slice(1)].map((c) => c + c).join("")}` : h).toLowerCase();
for (const [name, pair] of Object.entries(colors)) {
  const m = new RegExp(`--${IN_CSS[name]}:(?:light-dark\\((#\\w+),(#\\w+)\\)|(#\\w+))`).exec(css);
  assert.deepEqual([full(m[1] ?? m[3]), full(m[2] ?? m[3])], pair, `web: ${name}`);
  const k = new RegExp(`\\b${name} = color\\("${name}", 0x(\\w{6}), 0x(\\w{6})\\)`).exec(kt);
  assert.deepEqual([`#${k?.[1]}`.toLowerCase(), `#${k?.[2]}`.toLowerCase()], pair, `app: ${name}`);
}
console.log(`${Object.keys(colors).length} colors match in the web client and the app`);
for (const [name, text] of Object.entries(files)) assert.equal(read(name), text, `${name} is out of date. Run node shared/draw.mjs`);
console.log(`${Object.keys(files).length} drawing files match draw.mjs`);
// Every brand has to be complete, and its own colors have to stay readable: 4.5 to 1 for text, WCAG AA.
const channel = (v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4), glow = (h) => [1, 3, 5].reduce((n, i, k) => n + [0.2126, 0.7152, 0.0722][k] * channel(parseInt(h.slice(i, i + 2), 16) / 255), 0);
const contrast = (a, b) => { const [x, y] = [glow(a), glow(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
const PAIRS = [["ink", "backdrop"], ["muted", "backdrop"], ["ink", "tile"], ["muted", "tile"], ["ink", "raised"], ["accent", "backdrop"], ["danger", "raised"], ["onAccent", "accent"], ["drawerInk", "drawer"], ["drawerMuted", "drawer"], ["drawerInk", "drawerSelected"]];
const at = new URL("../brands/", import.meta.url), brands = readdirSync(at, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name);
for (const id of brands) {
  const file = (name) => new URL(`${id}/files/${name}`, at), own = JSON.parse(readFileSync(file("brand.json"), "utf8")), all = { ...colors, ...own.colors };
  assert.ok(/^[a-z][a-z0-9]*$/.test(id), `${id}: a brand's folder is lowercase letters and digits, because Gradle names a build after it`);
  assert.ok(own.name?.trim(), `${id}: name is missing`); assert.ok([undefined, "device", "id", "en"].includes(own.language), `${id}: language is "id", "en" or "device"`); assert.ok(own.agents === undefined || (Array.isArray(own.agents) && own.agents.every((a) => /^[a-z][a-z0-9-]{1,31}$/.test(a))), `${id}: agents is a list of Nouride agent ids, like ["library"]`); assert.match(own.android?.applicationId ?? "", /^[a-z]\w*(\.[a-z]\w*)+$/, `${id}: android.applicationId needs at least two parts, like com.example.chat`);
  for (const name of [own.icon, own.art, own.logo, own.logoDark, ...Object.values(own.mascot ?? {})].filter(Boolean)) assert.ok(existsSync(file(name)), `${id}: files/${name} is missing`);
  for (const name of Object.keys(own.colors ?? {})) { assert.ok(name in colors, `${id}: no color is called ${name}`); assert.ok(own.colors[name].length === 2 && own.colors[name].every((c) => /^#[0-9a-f]{6}$/i.test(c)), `${id}: ${name} needs two colors like #0a6591, light then dark`); }
  for (const [text, ground] of PAIRS) for (const mode of [0, 1]) { const c = contrast(all[text][mode], all[ground][mode]); assert.ok(c >= 4.5, `${id}: ${text} on ${ground} is ${c.toFixed(2)} to 1 in ${mode ? "dark" : "light"} mode, and text needs 4.5`); }
}
console.log(`${brands.length} brands are complete and readable: ${brands.join(", ")}`);
// Every text that the code translates has to be in every language file, with the same {names}, and nothing extra is kept.
const walk = (dir) => readdirSync(dir, { withFileTypes: true }).flatMap((d) => (d.isDirectory() ? walk(new URL(`${d.name}/`, dir)) : [new URL(d.name, dir)]));
const keys = new Set(), names = (text) => [...new Set(text.match(/\{\w+\}/g))].sort();
const code = [["../web/src/", /\.tsx?$/], ["../android/app/src/main/", /\.kt$/], ["../android/core/src/main/", /\.kt$/]].flatMap(([dir, kind]) => walk(new URL(dir, import.meta.url)).filter((f) => kind.test(f.pathname)));
for (const f of code) for (const [, key] of readFileSync(f, "utf8").matchAll(/\b(?:t|tr|tell|said|word)\(("(?:[^"\\]|\\.)*")/g)) keys.add(JSON.parse(key));
const one = JSON.parse(read("words/one.json"));
for (const file of readdirSync(new URL("words/", import.meta.url)).filter((f) => f !== "one.json")) {
  const words = JSON.parse(read(`words/${file}`));
  assert.deepEqual([...keys].filter((k) => !words[k]?.trim()), [], `${file} lacks these texts`);
  assert.deepEqual(Object.keys(words).filter((k) => !keys.has(k)), [], `${file} has texts that nothing shows any more`);
  for (const [k, v] of Object.entries(words)) assert.deepEqual(names(v), names(k), `${file}: ${k}`);
}
for (const [k, v] of Object.entries(one)) { assert.ok(keys.has(k), `one.json: ${k}`); assert.deepEqual(names(v), names(k), `one.json: ${k}`); }
console.log(`${keys.size} texts are translated in every language`);
