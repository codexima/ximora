// Warna web dan app harus sama dengan warna.json. Jalankan: node bersama/periksa.mjs
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
const baca = (p) => readFileSync(new URL(p, import.meta.url), "utf8"), warna = JSON.parse(baca("warna.json"));
const css = baca("../web/src/styles.css"), kt = baca("../android/app/src/main/kotlin/id/paimon/app/rupa/Warna.kt");
const DI_CSS = { latar: "bg", tinta: "ink", redup: "mute", garis: "line", petak: "tint", angkat: "raise", aksen: "accent", diAksen: "on", laci: "side", laciTinta: "side-ink", laciRedup: "side-mute", laciPilih: "side-hit" };
const penuh = (h) => (h.length === 4 ? `#${[...h.slice(1)].map((c) => c + c).join("")}` : h).toLowerCase();
for (const [nama, pasangan] of Object.entries(warna)) {
  const m = new RegExp(`--${DI_CSS[nama]}:(?:light-dark\\((#\\w+),(#\\w+)\\)|(#\\w+))`).exec(css);
  assert.deepEqual([penuh(m[1] ?? m[3]), penuh(m[2] ?? m[3])], pasangan, `web: ${nama}`);
  const k = new RegExp(`\\b${nama} = warna\\(0x(\\w{6}), 0x(\\w{6})\\)`).exec(kt);
  assert.deepEqual([`#${k?.[1]}`.toLowerCase(), `#${k?.[2]}`.toLowerCase()], pasangan, `app: ${nama}`);
}
console.log(`${Object.keys(warna).length} warna sama di web dan app`);
