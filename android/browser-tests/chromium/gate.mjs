// Artifacts behind a fake gate that imitates Cloudflare Access: without a valid CF_Authorization cookie, every request is
// redirected to a login page. The question: does that cookie travel along when an artifact page requests its own files?
// The page and its policy mirror Nouride 0.8.71 (artifact-policy.ts, artifact-folder.ts). This is not the real Access.
import chromium from "@sparticuz/chromium"; import puppeteer from "puppeteer-core"; import { createServer } from "node:http";
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64");
const T = "a".repeat(64), D = `/artifact/${T}/`;
const files = { "index.html": ["text/html", `<!doctype html><link rel=stylesheet href=a.css><p id=p>halo</p><img id=g src=a.png><script src=a.js></script><script type=module src=m.js></script><script>fetch("a.json").then(r=>r.json()).then(()=>window.F=1).catch(()=>{})</script>`], "a.css": ["text/css", "#p{color:rgb(1,2,3)}"], "a.png": ["image/png", png], "a.js": ["text/javascript", "window.J=1"], "m.js": ["text/javascript", "window.M=1"], "a.json": ["application/json", "{}"] };
let passThrough = false, requests = [];
const srv = createServer((q, s) => {
  const u = new URL(q.url, "http://x"), signedIn = /CF_Authorization=valid/.test(q.headers.cookie ?? ""), name = u.pathname.startsWith(D) ? u.pathname.slice(D.length) : null;
  if (name) requests.push([name, q.headers["sec-fetch-dest"], q.headers["sec-fetch-site"], signedIn]);
  if (u.pathname === "/login") return s.writeHead(200, { "content-type": "text/html" }).end("login");
  if (!signedIn && !(passThrough && name)) return s.writeHead(302, { location: "/login" }).end();
  if (name === null) return s.writeHead(200, { "content-type": "text/html" }).end(`<iframe sandbox="allow-scripts allow-downloads" src="${D}index.html"></iframe>`);
  const f = files[name]; if (!f || (f[0] === "text/html" && q.headers["sec-fetch-dest"] !== "iframe")) return s.writeHead(404).end();
  const d = `http://${q.headers.host}${D}`;
  s.writeHead(200, { "content-type": f[0], "cache-control": "private, no-store", ...(f[0] === "text/html" ? { "content-security-policy": `sandbox allow-scripts allow-downloads; default-src 'none'; script-src 'unsafe-inline' ${d}; style-src 'unsafe-inline' ${d}; img-src data: ${d}; connect-src ${d}; frame-ancestors 'self'; base-uri 'none'` } : { "access-control-allow-origin": "*" }) }).end(f[1]);
}).listen(0, "127.0.0.1"); await new Promise((r) => srv.once("listening", r));
const A = `http://localhost:${srv.address().port}`; srv.close; const loose = /web-security|site-isolation|IsolateOrigins|insecure-content/i;
const S2 = createServer((q, s) => srv.emit("request", q, s)).listen(0, "localhost"); await new Promise((r) => S2.once("listening", r)); const B = `http://localhost:${S2.address().port}`;
async function attempt(title, sameSite, blocked, open) {
  const b = await puppeteer.launch({ args: [...chromium.args.filter((x) => !loose.test(x)), "--no-sandbox", ...(blocked ? ["--test-third-party-cookie-phaseout"] : [])], executablePath: await chromium.executablePath(), headless: "shell" });
  passThrough = open; requests = []; const p = await b.newPage();
  await p.setCookie({ name: "CF_Authorization", value: "valid", url: B, httpOnly: true, ...(sameSite && { sameSite }), ...(sameSite === "None" && { secure: true }) });
  await p.goto(B + "/"); await new Promise((r) => setTimeout(r, 900));
  const f = p.frames()[1]; const h = await f.evaluate(() => ({ url: location.pathname.slice(0, 9), css: getComputedStyle(document.querySelector("#p") ?? document.body).color === "rgb(1, 2, 3)", image: !!document.querySelector("#g")?.naturalWidth, script: !!window.J, module: !!window.M, fetch: !!window.F })).catch((e) => String(e).slice(0, 90));
  console.log(title.padEnd(40), JSON.stringify(h)); console.log("   ", requests.map((x) => `${x[0]}:${x[1]}/${x[2]}/cookie=${x[3]}`).join("  ")); await b.close();
}
await attempt("cookie, SameSite not set", undefined, false, false);
await attempt("cookie, SameSite=Lax", "Lax", false, false);
await attempt("cookie, SameSite=None", "None", false, false);
await attempt("cookie, SameSite=None, third parties blocked", "None", true, false);
await attempt("path /artifact/ let through", "Lax", false, true);
process.exit(0);
