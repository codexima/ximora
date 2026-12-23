import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { follow, sseReader } from "../src/engine/stream.ts";

const jeda = (ms) => new Promise((r) => setTimeout(r, ms));
/** A small SSE server; `respond(req, res, nth)` handles each connection. */
async function server(jawab) { let n = 0; const s = http.createServer((q, r) => jawab(q, r, ++n)); await new Promise((r) => s.listen(0, "127.0.0.1", r)); return { url: `http://127.0.0.1:${s.address().port}/`, tutup: () => { s.closeAllConnections(); s.close(); }, jumlah: () => n }; }
const buka = (r) => r.writeHead(200, { "content-type": "text/event-stream" });
const catat = () => { const c = { row: [], up: 0, down: 0, lost: 0, tolak: null }; return [c, { row: (x) => c.row.push(x.seq), pulse() {}, up: () => c.up++, down: () => c.down++, lost: () => c.lost++, refused: async (res) => { c.tolak = await res.text(); } }]; };
const cepat = { wait: () => 5 };

test("blok SSE utuh walau datangnya sehuruf demi sehuruf", () => {
  const dapat = [], baca = sseReader((b) => dapat.push(b));
  for (const c of 'retry: 3000\n\n: tanda hidup\n\nid: 7\n\nid: 8\r\ndata: {"a":\r\ndata: 1}\r\n\r\nevent: hello\ndata: x\n\n') baca(c);
  assert.deepEqual(dapat, [{ id: "7" }, { id: "8", data: '{"a":\n1}' }, { name: "hello", data: "x" }]);
});
test("50 kali putus di titik acak: tidak ada baris hilang atau dobel", async () => {
  const semua = Array.from({ length: 400 }, (_, i) => i + 1);
  const s = await server((q, r, ke) => { buka(r); const dari = Number(q.headers["last-event-id"] ?? 0); r.write(`id: ${dari}\n\n`); const teks = semua.filter((x) => x > dari).map((x) => `id: ${x}\ndata: {"seq":${x}}\n\n`).join(""); if (ke > 50) r.write(teks); else { r.write(teks.slice(0, 20 + Math.floor(Math.random() * 300))); setTimeout(() => r.destroy(), 3); } });
  const [c, on] = catat(), f = follow(s.url, on, cepat);
  for (let i = 0; i < 400 && c.row.length < 400; i++) await jeda(10);
  f.close(); s.tutup(); assert.deepEqual(c.row, semua); assert.ok(s.jumlah() > 40);
});
test("server diam lebih lama dari batas dianggap mati", async () => {
  const s = await server((q, r) => { buka(r); r.write("id: 1\n\n"); }), [c, on] = catat(), f = follow(s.url, on, { ...cepat, silence: 60 });
  await jeda(400); f.close(); s.tutup(); assert.ok(s.jumlah() >= 3); assert.ok(c.down >= 2);
});
test("tanda hidup menjaga sambungan yang sepi", async () => {
  const s = await server((q, r) => { buka(r); const t = setInterval(() => r.write(": keep-alive\n\n"), 20); r.on("close", () => clearInterval(t)); }), [c, on] = catat(), f = follow(s.url, on, { ...cepat, silence: 80 });
  await jeda(400); f.close(); s.tutup(); assert.equal(s.jumlah(), 1); assert.equal(c.down, 0);
});
test("401 menghentikan aliran, dan isinya masih bisa dibaca", async () => {
  const s = await server((q, r) => { r.writeHead(401, { "content-type": "application/json" }); r.end('{"error":"unauthorized"}'); }), [c, on] = catat(); follow(s.url, on, cepat);
  await jeda(150); s.tutup(); assert.equal(s.jumlah(), 1); assert.equal(c.tolak, '{"error":"unauthorized"}');
});
test("epoch baru, reset, dan gap meminta riwayat diambil ulang", async () => {
  const s = await server((q, r, ke) => { buka(r); r.write(`event: hello\ndata: {"version":"1.12","epoch":"e${ke}"}\n\n`); if (ke === 1) { r.write('event: gap\ndata: {"since":1,"until":2}\n\nevent: reset\ndata: {"latest":1}\n\n'); setTimeout(() => r.end(), 20); } }), [c, on] = catat(), f = follow(s.url, on, cepat);
  await jeda(200); f.close(); s.tutup(); assert.equal(c.lost, 3); assert.equal(c.up, 2);
});
