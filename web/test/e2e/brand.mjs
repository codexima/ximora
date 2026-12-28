// One build, three brands: the default, the paimon folder, and one made up here with a name, colors and no drawings.
// Run `npm run build:nouride` first, then `node test/e2e/brand.mjs [screenshot folder]`.
import chromium from "@sparticuz/chromium"; import puppeteer from "puppeteer-core"; import { spawn } from "node:child_process"; import assert from "node:assert/strict"; import { mkdtempSync, writeFileSync } from "node:fs"; import { tmpdir } from "node:os"; import { join } from "node:path";
const shots = process.argv[2], b = await puppeteer.launch({ args: [...chromium.args, "--no-sandbox"], executablePath: await chromium.executablePath(), headless: "shell" });
const own = mkdtempSync(join(tmpdir(), "brand-")); writeFileSync(join(own, "brand.json"), JSON.stringify({ name: "Rumah", agents: ["pustaka"], colors: { accent: ["#1f6b3a", "#8fe0a8"], onAccent: ["#ffffff", "#06240f"] }, cover: { colors: 1, pattern: 1 } }));
const look = async (title, files, expect) => {
  const PORT = 4900 + Math.floor(Math.random() * 90), srv = spawn(process.execPath, [new URL("../fake-nouride.mjs", import.meta.url).pathname], { env: { ...process.env, PORT, GATE: "0", ...(files ? { BRAND_FILES: files } : {}) }, stdio: ["ignore", "pipe", "inherit"] });
  await new Promise((r) => srv.stdout.once("data", r));
  const p = await b.newPage(), errors = []; p.on("pageerror", (e) => errors.push(String(e))); await p.setViewport({ width: 1280, height: 800 });
  try {
    await p.goto(`http://localhost:${PORT}/sign-in`); await p.goto(`http://localhost:${PORT}/ximora/`); await p.waitForSelector(".hello h1", { timeout: 8000 });
    expect(await p.evaluate(() => ({ title: document.title, chats: document.querySelector(".chats").innerText, name: document.querySelector(".brand b").innerText, greeting: document.querySelector(".hello h1").innerText, letter: document.querySelector(".brand svg text")?.textContent, face: !!document.querySelector(".hello .mascot"), icon: document.querySelector("link[rel=icon]").href, main: getComputedStyle(document.querySelector(".side .new")).backgroundColor })));
    for (const scheme of ["light", "dark"]) if (shots) { await p.emulateMediaFeatures([{ name: "prefers-color-scheme", value: scheme }]); await p.screenshot({ path: `${shots}/brand-${title}-${scheme}.png` }); }
    assert.deepEqual(errors, []); console.log("ok  ", title);
  } catch (e) { console.log("FAIL", title, e.message); process.exitCode = 1; }
  srv.kill(); await p.close();
};
await look("ximora", "", (x) => { assert.equal(x.title, "Ximora"); assert.equal(x.name, "Ximora"); assert.equal(x.face, false); assert.match(x.greeting, /^Where shall we start\?$/, "follows this English browser"); assert.equal(x.letter, undefined); });
await look("paimon", new URL("../../../brands/paimon/files/", import.meta.url).pathname, (x) => { assert.doesNotMatch(x.chats, /pustaka/i, "not listed, so not shown"); assert.equal(x.title, "PAIMON"); assert.equal(x.name, "PAIMON"); assert.equal(x.face, true); assert.match(x.greeting, /^Mulai dari mana\?$/, "starts in Indonesian"); });
await look("own", own, (x) => { assert.match(x.chats, /Pustaka \d+/, "an agent listed in brand.json shows"); assert.doesNotMatch(x.chats, /Telegram/, "and its Telegram chats never do"); assert.equal(x.title, "Rumah"); assert.equal(x.letter, "R"); assert.equal(x.main, "rgb(31, 107, 58)"); });
await b.close();
