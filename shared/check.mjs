// The web and app colors must match colors.json, and the drawings must match draw.mjs. Run: node shared/check.mjs
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { files } from "./draw.mjs";
const read = (p) => readFileSync(new URL(p, import.meta.url), "utf8"), colors = JSON.parse(read("colors.json"));
const css = read("../web/src/styles.css"), kt = read("../android/app/src/main/kotlin/id/paimon/app/ui/Theme.kt");
const IN_CSS = { backdrop: "bg", ink: "ink", muted: "mute", hairline: "line", tile: "tint", raised: "raise", accent: "accent", onAccent: "on", danger: "bad", roof: "roof", drawer: "side", drawerInk: "side-ink", drawerMuted: "side-mute", drawerSelected: "side-hit" };
const full = (h) => (h.length === 4 ? `#${[...h.slice(1)].map((c) => c + c).join("")}` : h).toLowerCase();
for (const [name, pair] of Object.entries(colors)) {
  const m = new RegExp(`--${IN_CSS[name]}:(?:light-dark\\((#\\w+),(#\\w+)\\)|(#\\w+))`).exec(css);
  assert.deepEqual([full(m[1] ?? m[3]), full(m[2] ?? m[3])], pair, `web: ${name}`);
  const k = new RegExp(`\\b${name} = color\\(0x(\\w{6}), 0x(\\w{6})\\)`).exec(kt);
  assert.deepEqual([`#${k?.[1]}`.toLowerCase(), `#${k?.[2]}`.toLowerCase()], pair, `app: ${name}`);
}
console.log(`${Object.keys(colors).length} colors match in the web client and the app`);
for (const [name, text] of Object.entries(files)) assert.equal(read(name), text, `${name} is out of date. Run node shared/draw.mjs`);
console.log(`${Object.keys(files).length} drawing files match draw.mjs`);
