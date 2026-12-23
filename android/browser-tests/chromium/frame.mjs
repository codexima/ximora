// Two questions from the TSD, in the Chromium engine: the same frame.html, the same fake server. WebView uses this engine
// too, but a result here is still not a result on a phone. Run: node frame.mjs <fake server address>
import chromium from "@sparticuz/chromium"; import puppeteer from "puppeteer-core"; import { readFileSync } from "node:fs"; import assert from "node:assert/strict";
const A = process.argv[2], framePage = readFileSync(new URL("../../../shared/frame/frame.html", import.meta.url), "utf8").replace("__NONCE__", "abc");
const loose = /web-security|site-isolation|IsolateOrigins|insecure-content/i;
const b = await puppeteer.launch({ args: [...chromium.args.filter((x) => !loose.test(x)), "--no-sandbox"], executablePath: await chromium.executablePath(), headless: "shell" });
const api = async (route, body, cookie) => { const r = await fetch(`${A}/api/control/${route}`, { method: "POST", headers: { "content-type": "application/json", ...(cookie && { cookie }) }, body: JSON.stringify(body) }); return { r, j: await r.json() }; };
const session = (await api("auth/device", { token: "trial" })).r.headers.get("set-cookie").split(";")[0];
const ticket = async (n) => A + (await api("artifacts/view", { agent: "nouva", path: `artifacts/${n}/index.html` }, session)).j.src;
const open = async (name, channel) => {
  const p = await b.newPage(); await p.setViewport({ width: 390, height: 760, deviceScaleFactor: 2 });
  const [host] = [new URL(A).hostname]; await p.setCookie({ name: "nouride_session", value: "secret", domain: host, path: "/" });
  await p.setRequestInterception(true);
  p.on("request", (r) => r.url() === `${A}/__paimon/frame.html` ? r.respond({ status: 200, contentType: "text/html", headers: { "content-security-policy": `default-src 'none'; script-src 'nonce-abc'; style-src 'unsafe-inline'; frame-src ${A}/artifact/; base-uri 'none'; form-action 'none'` }, body: framePage }) : r.url().startsWith(`${A}/artifact/`) ? r.continue() : r.abort());
  await p.goto(`${A}/__paimon/frame.html`);
  await p.evaluate((m) => { window.received = []; const c = new MessageChannel(); c.port1.onmessage = (e) => window.received.push(JSON.parse(e.data)); window.postMessage(JSON.stringify(m), "*", [c.port2]); }, { src: await ticket(name), channel, title: name });
  await new Promise((r) => setTimeout(r, 1200)); return p;
};
const plain = await b.newPage(); assert.equal((await plain.goto(await ticket("patungan"))).status(), 404); console.log("ok  an artifact page is refused outside the frame");
const u = await open("uji", "k".repeat(32)), received = await u.evaluate(() => window.received);
const reports = received.filter((x) => x.kind === "probe"); assert.equal(reports.length, 1); console.log("ok  only the report with the right channel is passed on");
for (const [k, v] of Object.entries(JSON.parse(reports[0].payload).results)) { assert.equal(v, "denied", k); console.log("ok  denied:", k); }
assert.equal(u.url(), `${A}/__paimon/frame.html`); assert.ok(received.some((x) => x.kind === "loaded"));
const k = await open("patungan", "m".repeat(32)); const f = k.frames().find((x) => x.url().includes("/artifact/"));
await f.$eval("#o", (e) => { e.value = "4"; e.dispatchEvent(new Event("input")); }); assert.match(await f.$eval("#h", (e) => e.textContent), /71\.000/); console.log("ok  the calculator works inside the frame");
if (process.argv[3]) await k.screenshot({ path: process.argv[3] });
await b.close();
