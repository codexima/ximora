import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { follow, sseReader } from "../src/engine/stream.ts";

const pause = (ms) => new Promise((r) => setTimeout(r, ms));
/** A small SSE server; `respond(req, res, nth)` handles each connection. */
async function server(respond) { let n = 0; const s = http.createServer((q, r) => respond(q, r, ++n)); await new Promise((r) => s.listen(0, "127.0.0.1", r)); return { url: `http://127.0.0.1:${s.address().port}/`, close: () => { s.closeAllConnections(); s.close(); }, count: () => n }; }
const open = (r) => r.writeHead(200, { "content-type": "text/event-stream" });
const recorder = () => { const c = { row: [], up: 0, down: 0, lost: 0, refusal: null }; return [c, { row: (x) => c.row.push(x.seq), pulse() {}, up: () => c.up++, down: () => c.down++, lost: () => c.lost++, refused: async (res) => { c.refusal = await res.text(); } }]; };
const FAST = { wait: () => 5 };

test("SSE blocks are whole even when they arrive letter by letter", () => {
  const got = [], read = sseReader((b) => got.push(b));
  for (const c of 'retry: 3000\n\n: keep-alive\n\nid: 7\n\nid: 8\r\ndata: {"a":\r\ndata: 1}\r\n\r\nevent: hello\ndata: x\n\n') read(c);
  assert.deepEqual(got, [{ id: "7" }, { id: "8", data: '{"a":\n1}' }, { name: "hello", data: "x" }]);
});
test("50 drops at random points: no row lost or duplicated", async () => {
  const all = Array.from({ length: 400 }, (_, i) => i + 1);
  const s = await server((q, r, nth) => { open(r); const from = Number(q.headers["last-event-id"] ?? 0); r.write(`id: ${from}\n\n`); const text = all.filter((x) => x > from).map((x) => `id: ${x}\ndata: {"seq":${x}}\n\n`).join(""); if (nth > 50) r.write(text); else { r.write(text.slice(0, 20 + Math.floor(Math.random() * 300))); setTimeout(() => r.destroy(), 3); } });
  const [c, on] = recorder(), f = follow(s.url, on, FAST);
  for (let i = 0; i < 400 && c.row.length < 400; i++) await pause(10);
  f.close(); s.close(); assert.deepEqual(c.row, all); assert.ok(s.count() > 40);
});
test("a server silent past the limit counts as dead", async () => {
  const s = await server((q, r) => { open(r); r.write("id: 1\n\n"); }), [c, on] = recorder(), f = follow(s.url, on, { ...FAST, silence: 60 });
  await pause(400); f.close(); s.close(); assert.ok(s.count() >= 3); assert.ok(c.down >= 2);
});
test("keep-alives hold a quiet connection", async () => {
  const s = await server((q, r) => { open(r); const t = setInterval(() => r.write(": keep-alive\n\n"), 20); r.on("close", () => clearInterval(t)); }), [c, on] = recorder(), f = follow(s.url, on, { ...FAST, silence: 80 });
  await pause(400); f.close(); s.close(); assert.equal(s.count(), 1); assert.equal(c.down, 0);
});
test("a 401 stops the stream, and its body can still be read", async () => {
  const s = await server((q, r) => { r.writeHead(401, { "content-type": "application/json" }); r.end('{"error":"unauthorized"}'); }), [c, on] = recorder(); follow(s.url, on, FAST);
  await pause(150); s.close(); assert.equal(s.count(), 1); assert.equal(c.refusal, '{"error":"unauthorized"}');
});
test("a new epoch, reset and gap ask for history again", async () => {
  const s = await server((q, r, nth) => { open(r); r.write(`event: hello\ndata: {"version":"1.12","epoch":"e${nth}"}\n\n`); if (nth === 1) { r.write('event: gap\ndata: {"since":1,"until":2}\n\nevent: reset\ndata: {"latest":1}\n\n'); setTimeout(() => r.end(), 20); } }), [c, on] = recorder(), f = follow(s.url, on, FAST);
  await pause(200); f.close(); s.close(); assert.equal(c.lost, 3); assert.equal(c.up, 2);
});
