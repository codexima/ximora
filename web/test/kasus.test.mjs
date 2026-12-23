/** Kasus di `bersama/kasus/rangkai.json`, dijalankan juga oleh `RangkaiTes.kt`: web dan app membaca kejadian yang sama dengan hasil yang sama. */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { Live, cardsOf } from "../src/engine/reduce.ts";

const KEADAAN = { running: "jalan", done: "beres", failed: "gagal", cancelled: "dihentikan", interrupted: "dihentikan" }, LANGKAH = { run: "jalan", ok: "beres", fail: "gagal" };
for (const k of JSON.parse(readFileSync(new URL("../../bersama/kasus/rangkai.json", import.meta.url), "utf8"))) test(k.nama, () => {
  const rows = k.baris.map(([kind, data], i) => ({ seq: i + 1, at: 1000 + i * 100, turnId: "t1", agentId: "a", gatewayId: "local", chatId: "c", kind, data })), l = new Live("t1"), h = k.harap;
  rows.forEach((r) => l.take(r));
  if (k.ulang) rows.forEach((r) => assert.equal(l.take(r), false));
  const { steps, pages, waits } = l.read();
  assert.equal(l.reply, h.jawaban); assert.equal(KEADAAN[l.status], h.keadaan); assert.equal(l.aside, !!h.sampingan);
  if (h.langkah) assert.deepEqual(steps.map((s) => [s.text, LANGKAH[s.state], ...(s.detail ? [s.detail] : [])]), h.langkah);
  if ("izin" in h) assert.equal(waits ?? null, h.izin);
  if (h.artifact) assert.deepEqual(cardsOf(pages).map((a) => [a.id, a.path]), h.artifact);
});
