// Artifact di balik gerbang tiruan yang meniru Cloudflare Access: tanpa cookie CF_Authorization yang sah, semua
// permintaan dialihkan ke halaman login. Pertanyaannya: apa cookie itu ikut waktu halaman artifact meminta filenya
// sendiri? Halaman dan aturannya meniru Nouride 0.8.71 (artifact-policy.ts, artifact-folder.ts). Ini bukan Access asli.
import chromium from "@sparticuz/chromium"; import puppeteer from "puppeteer-core"; import { createServer } from "node:http";
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64");
const T = "a".repeat(64), D = `/artifact/${T}/`;
const isi = { "index.html": ["text/html", `<!doctype html><link rel=stylesheet href=a.css><p id=p>halo</p><img id=g src=a.png><script src=a.js></script><script type=module src=m.js></script><script>fetch("a.json").then(r=>r.json()).then(()=>window.F=1).catch(()=>{})</script>`], "a.css": ["text/css", "#p{color:rgb(1,2,3)}"], "a.png": ["image/png", png], "a.js": ["text/javascript", "window.J=1"], "m.js": ["text/javascript", "window.M=1"], "a.json": ["application/json", "{}"] };
let lewat = false, catat = [];
const srv = createServer((q, s) => {
  const u = new URL(q.url, "http://x"), ada = /CF_Authorization=sah/.test(q.headers.cookie ?? ""), nama = u.pathname.startsWith(D) ? u.pathname.slice(D.length) : null;
  if (nama) catat.push([nama, q.headers["sec-fetch-dest"], q.headers["sec-fetch-site"], ada]);
  if (u.pathname === "/masuk") return s.writeHead(200, { "content-type": "text/html" }).end("login");
  if (!ada && !(lewat && nama)) return s.writeHead(302, { location: "/masuk" }).end();
  if (nama === null) return s.writeHead(200, { "content-type": "text/html" }).end(`<iframe sandbox="allow-scripts allow-downloads" src="${D}index.html"></iframe>`);
  const f = isi[nama]; if (!f || (f[0] === "text/html" && q.headers["sec-fetch-dest"] !== "iframe")) return s.writeHead(404).end();
  const d = `http://${q.headers.host}${D}`;
  s.writeHead(200, { "content-type": f[0], "cache-control": "private, no-store", ...(f[0] === "text/html" ? { "content-security-policy": `sandbox allow-scripts allow-downloads; default-src 'none'; script-src 'unsafe-inline' ${d}; style-src 'unsafe-inline' ${d}; img-src data: ${d}; connect-src ${d}; frame-ancestors 'self'; base-uri 'none'` } : { "access-control-allow-origin": "*" }) }).end(f[1]);
}).listen(0, "127.0.0.1"); await new Promise((r) => srv.once("listening", r));
const A = `http://localhost:${srv.address().port}`; srv.close; const longgar = /web-security|site-isolation|IsolateOrigins|insecure-content/i;
const S2 = createServer((q, s) => srv.emit("request", q, s)).listen(0, "localhost"); await new Promise((r) => S2.once("listening", r)); const B = `http://localhost:${S2.address().port}`;
async function coba(judul, sameSite, blokir, bebas) {
  const b = await puppeteer.launch({ args: [...chromium.args.filter((x) => !longgar.test(x)), "--no-sandbox", ...(blokir ? ["--test-third-party-cookie-phaseout"] : [])], executablePath: await chromium.executablePath(), headless: "shell" });
  lewat = bebas; catat = []; const p = await b.newPage();
  await p.setCookie({ name: "CF_Authorization", value: "sah", url: B, httpOnly: true, ...(sameSite && { sameSite }), ...(sameSite === "None" && { secure: true }) });
  await p.goto(B + "/"); await new Promise((r) => setTimeout(r, 900));
  const f = p.frames()[1]; const h = await f.evaluate(() => ({ url: location.pathname.slice(0, 9), css: getComputedStyle(document.querySelector("#p") ?? document.body).color === "rgb(1, 2, 3)", gambar: !!document.querySelector("#g")?.naturalWidth, skrip: !!window.J, modul: !!window.M, fetch: !!window.F })).catch((e) => String(e).slice(0, 90));
  console.log(judul.padEnd(40), JSON.stringify(h)); console.log("   ", catat.map((x) => `${x[0]}:${x[1]}/${x[2]}/cookie=${x[3]}`).join("  ")); await b.close();
}
await coba("cookie, SameSite tidak diisi", undefined, false, false);
await coba("cookie, SameSite=Lax", "Lax", false, false);
await coba("cookie, SameSite=None", "None", false, false);
await coba("cookie, SameSite=None, pihak ketiga diblokir", "None", true, false);
await coba("jalur /artifact/ dilewatkan", "Lax", false, true);
process.exit(0);
