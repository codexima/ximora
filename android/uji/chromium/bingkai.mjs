// Dua pertanyaan TSD, di mesin Chromium: bingkai.html yang sama, server tiruan yang sama. WebView memakai mesin ini
// juga, tapi hasil di sini tetap bukan hasil di HP. Jalankan: node bingkai.mjs <alamat server tiruan>
import chromium from "@sparticuz/chromium"; import puppeteer from "puppeteer-core"; import { readFileSync } from "node:fs"; import assert from "node:assert/strict";
const A = process.argv[2], bingkai = readFileSync(new URL("../../../bersama/bingkai/bingkai.html", import.meta.url), "utf8").replace("__NONCE__", "abc");
const longgar = /web-security|site-isolation|IsolateOrigins|insecure-content/i;
const b = await puppeteer.launch({ args: [...chromium.args.filter((x) => !longgar.test(x)), "--no-sandbox"], executablePath: await chromium.executablePath(), headless: "shell" });
const api = async (jalur, isi, cookie) => { const r = await fetch(`${A}/api/control/${jalur}`, { method: "POST", headers: { "content-type": "application/json", ...(cookie && { cookie }) }, body: JSON.stringify(isi) }); return { r, j: await r.json() }; };
const sesi = (await api("auth/device", { token: "coba" })).r.headers.get("set-cookie").split(";")[0];
const tiket = async (n) => A + (await api("artifacts/view", { agent: "nouva", path: `artifacts/${n}/index.html` }, sesi)).j.src;
const buka = async (nama, kanal) => {
  const p = await b.newPage(); await p.setViewport({ width: 390, height: 760, deviceScaleFactor: 2 });
  const [host] = [new URL(A).hostname]; await p.setCookie({ name: "nouride_session", value: "rahasia", domain: host, path: "/" });
  await p.setRequestInterception(true);
  p.on("request", (r) => r.url() === `${A}/__paimon/bingkai.html` ? r.respond({ status: 200, contentType: "text/html", headers: { "content-security-policy": `default-src 'none'; script-src 'nonce-abc'; style-src 'unsafe-inline'; frame-src ${A}/artifact/; base-uri 'none'; form-action 'none'` }, body: bingkai }) : r.url().startsWith(`${A}/artifact/`) ? r.continue() : r.abort());
  await p.goto(`${A}/__paimon/bingkai.html`);
  await p.evaluate((m) => { window.dapat = []; const c = new MessageChannel(); c.port1.onmessage = (e) => window.dapat.push(JSON.parse(e.data)); window.postMessage(JSON.stringify(m), "*", [c.port2]); }, { src: await tiket(nama), kanal, judul: nama });
  await new Promise((r) => setTimeout(r, 1200)); return p;
};
const polos = await b.newPage(); assert.equal((await polos.goto(await tiket("patungan"))).status(), 404); console.log("ok  halaman artifact ditolak di luar bingkai");
const u = await buka("uji", "k".repeat(32)), dapat = await u.evaluate(() => window.dapat);
const lapor = dapat.filter((x) => x.jenis === "uji"); assert.equal(lapor.length, 1); console.log("ok  cuma laporan dengan kanal yang benar yang diteruskan");
for (const [k, v] of Object.entries(JSON.parse(lapor[0].isi).hasil)) { assert.equal(v, "ditolak", k); console.log("ok  ditolak:", k); }
assert.equal(u.url(), `${A}/__paimon/bingkai.html`); assert.ok(dapat.some((x) => x.jenis === "termuat"));
const k = await buka("patungan", "m".repeat(32)); const f = k.frames().find((x) => x.url().includes("/artifact/"));
await f.$eval("#o", (e) => { e.value = "4"; e.dispatchEvent(new Event("input")); }); assert.match(await f.$eval("#h", (e) => e.textContent), /71\.000/); console.log("ok  kalkulatornya jalan di dalam bingkai");
if (process.argv[3]) await k.screenshot({ path: process.argv[3] });
await b.close();
