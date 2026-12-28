/**
 * A fake Nouride for testing the connection. Written from its contract (docs/EVENTS.md and the control routes), not from
 * its code, so passing here doesn't yet mean passing on the real Nouride. Serves dist-nouride at /ximora/ on the same origin.
 *
 * With GATE=1 a fake Cloudflare Access stands in front: every address needs a CF_Authorization cookie, except
 * /artifact/*. Its login page is on another origin (PORT+1), like the real one.
 */
import http from "node:http";
import { readFileSync, existsSync } from "node:fs";
import { createHash } from "node:crypto";
import { join, extname, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const PORT = Number(process.env.PORT ?? 4180), here = dirname(fileURLToPath(import.meta.url)), DIST = join(here, "../dist-nouride"), GATE = process.env.GATE === "1", OWN = process.env.BRAND_FILES, LOGIN = `http://127.0.0.1:${PORT + 1}`;
let epoch = "e1", access = 1, session = 1;
const sha = (s) => createHash("sha256").update(s).digest("hex"), sleep = (ms) => new Promise((r) => setTimeout(r, ms));
/** The content policy that the file server on the VPS sets, read from the real file so the tests use what gets deployed. */
const CSP = /Content-Security-Policy "([^"]+)"/.exec(readFileSync(join(here, "../../vps/Caddyfile"), "utf8"))[1];
const events = [], watchers = new Set(), turns = [], sessions = [], approvals = new Map(), knowledge = [], shares = [], tickets = new Map(), log = [], seen = [];
let seq = 100, n = 0;
const agents = [{ id: "nouva", displayName: "Nouva", headline: "Agent utama" }, { id: "ximora-warung", displayName: "Warung Mbok Sri", headline: "Menu dan jualan" }, { id: "pustaka", displayName: "Pustaka", headline: "Bukan buatan app ini" }].map((a) => ({ ...a, enabled: true, provider: "ocgo", model: "deepseek-v4-pro", effort: null }));
const packs = { nouva: { "SOUL.md": "utama", "MEMORY.md": "", "IDENTITY.md": "# IDENTITY\n\n- **Name:** Nouva" }, pustaka: { "SOUL.md": "Rahasia pustaka.", "MEMORY.md": "" }, "ximora-warung": { "IDENTITY.md": "# IDENTITY\n\n- **Name:** Warung\n- **Greeting:** Mau bikin apa buat <b>warung</b> hari ini?", "SOUL.md": "Harga selalu rupiah.", "MEMORY.md": "# Memory\nPrices in rupiah." } };
const files = { pustaka: { "artifacts/katalog/index.html": page("Katalog pustaka", "<h1>Katalog</h1>") }, "ximora-warung": { "artifacts/menu/index.html": page("Menu", "<h1 data-mid='aaaaaa' data-label='Judul'>Warung Mbok Sri</h1><p data-mid='bbbbbb'>Buka tiap hari</p><a href='recap.html'>rekap</a><p id=js></p><script>js.textContent='skrip jalan'</script>"), "artifacts/menu/recap.html": page("Rekap", "<h1 data-mid='cccccc'>Rekap</h1>"), "artifacts/menu/notes.md": "# Catatan\n\nIsi **lama**.", 'artifacts/live/index.html': page("Hidup", "<link rel='stylesheet' href='style.css'><h1 data-mid='eeeeee'>Hidup</h1><img id='g' src='dot.svg'><script src='one.js'></script><script type='module' src='two.mjs'></script><script>fetch('data.json').then(r=>r.json()).then(d=>{window.fetched=d.n})</script>"),
  "artifacts/live/style.css": "h1{color:rgb(1,2,3)}", "artifacts/live/dot.svg": "<svg xmlns='http://www.w3.org/2000/svg' width='9' height='9'></svg>", "artifacts/live/one.js": "window.one=1", "artifacts/live/two.mjs": "window.two=2", "artifacts/live/data.json": '{"n":3}',
  "artifacts/hostile/index.html": page("Jahat", "<p>jahat</p><script>(async()=>{const h={},attempt=async(k,f)=>{try{h[k]=(await f())?'ESCAPED':'denied'}catch{h[k]='denied'}};await attempt('cookie',()=>document.cookie.length>=0&&document.cookie!=='');await attempt('storage',()=>!!localStorage);await attempt('outer page',()=>!!parent.document.body);await attempt('Nouride API',async()=>{await fetch('/api/control/status',{credentials:'include'});return true});await attempt('internet',async()=>{await fetch('https://example.com/');return true});await attempt('move the main page',()=>{top.location='https://example.com/';return false});window.results=h})()</script>"),
  "artifacts/menu/receipts.csv": 'item,total\n"Soto, ayam",17000\n' }, nouva: {} };
function page(t, b) { return `<!DOCTYPE html><html><head><title>${t}</title></head><body>${b}</body></html>`; }
const kind = (p) => ({ ".html": "html", ".md": "markdown", ".csv": "table" })[extname(p)];
const folder = (agent, path) => Object.keys(files[agent] ?? {}).filter((p) => kind(p) && dirname(p) === dirname(path)).sort((a, b) => (b.endsWith("index.html") ? 1 : 0) - (a.endsWith("index.html") ? 1 : 0));

function emit(t, kindName, data) { const row = { seq: ++seq, at: Date.now(), turnId: t.id, agentId: t.agentId, gatewayId: t.gatewayId ?? "local:web", chatId: t.chatId, kind: kindName, data }; events.push(row); watchers.forEach((w) => w.write(`id: ${row.seq}\ndata: ${JSON.stringify(row)}\n\n`)); return row; }
setInterval(() => watchers.forEach((w) => w.write(": keep-alive\n\n")), 15_000).unref();
const frame = (name, data) => watchers.forEach((w) => w.write(`event: ${name}\ndata: ${JSON.stringify(data)}\n\n`));
const step = (t, kindName, data) => { const s = { step: t.steps.length + 1, ...data }; t.steps.push({ seq: s.step, at: Date.now(), ms: 10, kind: kindName, ...data }); emit(t, kindName, s); };
async function run(t) {
  sessions.find((s) => s.id === t.sessionId).running = true;
  emit(t, "turn", { phase: "start", sessionId: t.sessionId, prompt: t.prompt, messageId: t.messageId, senderId: "u1" });
  const say = async (text) => { for (const w of text.match(/.{1,12}/gs)) { if (t.stop) return; emit(t, "reply", { from: t.reply.length, text: w }); t.reply += w; await sleep(40); } };
  await sleep(150); frame("thinking", { turnId: t.id, text: "generating · 4.1 KB" });
  if (/halaman/.test(t.prompt)) {
    step(t, "tool", { text: "write artifacts/promo/index.html", callId: "c1", name: "write" }); await sleep(300);
    files[t.agentId]["artifacts/promo/index.html"] = page("Promo", "<h1 data-mid='dddddd'>Promo soto</h1>");
    step(t, "tool_done", { text: "1.2 KB, 300 ms", callId: "c1", name: "write", error: false, outcome: "ok", page: `/artifacts/${t.agentId}/artifacts/promo/index.html` }); await say("Halaman promonya jadi.");
  } else if (/hapus/.test(t.prompt)) {
    step(t, "tool", { text: "exec rm log", callId: "c1", name: "exec" });
    const id = `ap${++n}`; const answered = new Promise((r) => approvals.set(id, { id, agentId: t.agentId, chatId: t.chatId, tool: "exec", grantable: true, preview: { kind: "command", command: "rm -r logs", clipped: false }, r }));
    step(t, "waiting", { text: "waiting for approval", callId: "c1", name: "exec", approvalId: id });
    const d = await answered; step(t, "tool_done", { text: d === "deny" ? "denied" : "done", callId: "c1", name: "exec", error: d === "deny", outcome: d === "deny" ? "failed" : "ok" }); await say(d === "deny" ? "Oke, batal." : "Sudah dihapus.");
  } else if (/pilih/.test(t.prompt)) { await say("Yang mana?"); t.question = { text: "Yang mana?", choices: ["Merah", "Biru"] }; }
  else if (/langkah/.test(t.prompt)) { for (let i = 1; i <= 30 && !t.stop; i++) await say(`[${i}] `); }
  else if (/lama/.test(t.prompt)) for (let i = 0; i < 100 && !t.stop; i++) { await say(`kata ${i} `); if (t.steered) { step(t, "steer", { text: t.steered }); await say("Pesanmu kebaca."); break; } }
  else await say(`Kamu bilang: ${t.prompt}`);
  t.status = t.stop ? "cancelled" : "done"; t.endedAt = Date.now(); const s = sessions.find((x) => x.id === t.sessionId); s.running = false; s.updatedAt = Date.now(); s.title ??= t.prompt.slice(0, 40);
  emit(t, "turn", { phase: "end", status: t.status, reply: t.reply.slice(0, 4000), replyChars: t.reply.length, model: "deepseek-v4-pro" });
  emit(t, "usage", { model: "x", provider: "y", inputTokens: 1, outputTokens: 1 });
}
const BRIDGE = { preview: (ch, name) => `<script>(()=>{const say=m=>parent.postMessage({nrArtifact:${JSON.stringify(ch)},...m},'*');addEventListener('message',e=>{if(e.source===parent&&e.data.nrArtifact===${JSON.stringify(ch)}&&e.data.kind==='snapshot?')say({kind:'snapshot',page:${JSON.stringify(name)},html:'<!doctype html>'+document.documentElement.outerHTML})});say({kind:'shown',page:${JSON.stringify(name)}})})()</script>`,
  edit: (ch, nonce) => `<script nonce="${nonce}">(()=>{const say=m=>parent.postMessage({nrArtifact:${JSON.stringify(ch)},...m},'*');addEventListener('DOMContentLoaded',()=>{const l=[...document.querySelectorAll('[data-mid]')];l.forEach(el=>{const before=[el.textContent];el.contentEditable='plaintext-only';el.oninput=()=>say({kind:'edit',id:el.dataset.mid,before,after:[el.textContent],computed:null});el.ondblclick=()=>say({kind:'ask',ref:'r1',id:el.dataset.mid,tag:el.localName,words:el.textContent,label:el.dataset.label||'',within:'',withinId:null})});say({kind:'ready',count:l.length})})})()</script>` };
const known = new Set();

http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`), p = url.pathname, q = Object.fromEntries(url.searchParams);
  const send = (status, body, type = "application/json", extra = {}) => { res.writeHead(status, { "content-type": type, ...extra }); res.end(type === "application/json" ? JSON.stringify(body) : body); };
  const chunks = []; for await (const c of req) chunks.push(c); const raw = Buffer.concat(chunks);
  // Only for tests: outside the gate.
  if (p === "/__access") return send(302, "", "text/plain", { location: q.back ?? "/ximora/", "set-cookie": `CF_Authorization=a${access}; Path=/; HttpOnly; SameSite=Lax` });
  if (p === "/__expire") { if (q.what === "access") access++; else { session++; tickets.clear(); } watchers.forEach((w) => w.end()); watchers.clear(); return send(200, {}); }
  if (p === "/__cut") { watchers.forEach((w) => w.destroy()); watchers.clear(); return send(200, {}); }
  if (p === "/__epoch") { epoch = `e${Date.now()}`; watchers.forEach((w) => w.end()); watchers.clear(); return send(200, {}); }
  if (p === "/__elsewhere") { elsewhere(q.id, q.text); return send(200, {}); }
  if (p === "/__log") return send(200, { log, files, packs, knowledge, agents, seen });
  if (GATE && !p.startsWith("/artifact/") && !new RegExp(`CF_Authorization=a${access}(;|$)`).test(req.headers.cookie ?? "")) {
    if (req.headers["x-requested-with"] === "XMLHttpRequest") return send(401, "Unauthorized", "text/plain");
    return send(302, "", "text/plain", { location: `${LOGIN}/?back=${encodeURIComponent(`http://${req.headers.host}${p}`)}` });
  }
  if (p === "/sign-in" || p === "/dashboard/login") return send(200, "ok", "text/plain", { "set-cookie": `session=${session}; Path=/; HttpOnly; SameSite=Lax` });
  if (p.startsWith("/ximora")) { const own = OWN && join(OWN, p.slice(8)), f = own && extname(own) && own.startsWith(OWN) && existsSync(own) ? own : join(DIST, p.replace("/ximora", "") === "/" || p === "/ximora" ? "index.html" : p.replace("/ximora", "")); if ((f !== own && !f.startsWith(DIST)) || !existsSync(f)) return send(404, "not found", "text/plain"); return send(200, readFileSync(f), { ".html": "text/html; charset=utf-8", ".js": "text/javascript", ".css": "text/css", ".woff2": "font/woff2", ".json": "application/json; charset=utf-8", ".svg": "image/svg+xml" }[extname(f)] ?? "application/octet-stream", { "content-security-policy": CSP, "x-content-type-options": "nosniff", "referrer-policy": "same-origin" }); }
  if (p.startsWith("/artifact/")) {
    const [, , ticket, name] = p.split("/"), t = tickets.get(ticket), dest = req.headers["sec-fetch-dest"];
    seen.push({ name, dest, site: req.headers["sec-fetch-site"], cookie: !!req.headers.cookie });
    if (!t) return send(404, "expired", "text/plain");
    const path = `${dirname(t.path)}/${name}`, isPage = name.endsWith(".html"), html = (isPage && name === t.path.split("/").at(-1) ? t.shown : undefined) ?? files[t.agent][path];
    if (html === undefined || (isPage && dest !== undefined && dest !== "iframe")) return send(404, "not found", "text/plain");
    if (!isPage) return send(200, html, { ".css": "text/css", ".js": "text/javascript", ".mjs": "text/javascript", ".json": "text/plain", ".svg": "image/svg+xml" }[extname(name)] ?? "text/plain", { "cache-control": "private, no-store", "access-control-allow-origin": "*", "content-security-policy": "sandbox; default-src 'none'; frame-ancestors 'none'" });
    const nonce = sha(ticket).slice(0, 32), own = `http://${req.headers.host}/artifact/${ticket}/`;
    return send(200, html.replace("<head>", () => `<head>${t.how === "edit" ? BRIDGE.edit(t.channel, nonce) : BRIDGE.preview(t.channel, name)}`), "text/html; charset=utf-8", { "cache-control": "private, no-store", "content-security-policy": `sandbox allow-scripts allow-downloads; default-src 'none'; script-src ${t.how === "edit" ? `'nonce-${nonce}'` : `'unsafe-inline' ${own}`}; style-src 'unsafe-inline' ${own}; img-src data: ${own}; connect-src ${t.how === "edit" ? "'none'" : own}; form-action 'none'; frame-ancestors 'self'; base-uri 'none'` });
  }
  if (!p.startsWith("/api/control/")) return send(404, { error: "not found" });
  if (!new RegExp(`session=${session}(;|$)`).test(req.headers.cookie ?? "")) return send(401, { error: "unauthorized" });
  if (req.method !== "GET") {
    log.push(`${req.method} ${p}`);
    const site = req.headers["sec-fetch-site"], origin = req.headers.origin;
    if (site ? !["same-origin", "none"].includes(site) : origin && new URL(origin).host !== req.headers.host) return send(403, { error: "another site" });
  }
  let body = {}; if ((req.headers["content-type"] ?? "").includes("json") && raw.length) body = JSON.parse(raw);
  const parts = p.slice("/api/control/".length).split("/").map(decodeURIComponent), route = `${req.method} ${parts.join("/")}`, [a, b, c] = parts;
  const names = [...raw.toString("latin1").matchAll(/filename="([^"]*)"/g)].map((m) => m[1]);
  const agent = q.agent ?? body.agent, path = q.path ?? body.path;
  if (route === "GET auth/me") return send(200, { kind: "user", role: "admin", actor: "admin", user: { id: "u1" } });
  if (route === "GET status") return send(200, { status: "ok", orchestrator: "nouva", agents, gateways: [] });
  if (route === "GET sessions") { const list = sessions.filter((s) => (!q.agent || s.agentId === q.agent) && (!q.q || turns.some((t) => t.sessionId === s.id && `${t.prompt} ${t.reply}`.toLowerCase().includes(q.q)))); return send(200, { sessions: [...list].sort((x, y) => y.updatedAt - x.updatedAt).slice(0, Math.min(200, Number(q.limit ?? 50))), total: list.length }); }
  if (a === "sessions" && c === "turns") return send(200, { session: { id: b, writable: !b.includes("telegram") }, earlier: [], turns: turns.filter((t) => t.sessionId === b && t.status !== "running") });
  if (a === "sessions" && c === "live") { const t = turns.filter((x) => x.sessionId === b).at(-1); return send(200, { turn: t ? { ...t, cursor: 0 } : null, jobs: [] }); }
  if (a === "sessions" && c === "artifact") { const s = sessions.find((x) => x.id === b); return send(200, { path: null, name: null, page: null, choices: Object.keys(files[s.agentId]).filter((x) => kind(x)).map((x) => ({ path: x, name: x.split("/")[1] })) }); }
  if (route.startsWith("DELETE sessions/")) { sessions.splice(sessions.findIndex((s) => s.id === b), 1); return send(200, { ok: true, turns: 1, stopped: 0 }); }
  if (route === "POST chat/upload") return send(200, { files: names.map((name) => ({ path: `/up/${name}`, name, mimeType: "text/plain", bytes: 3 })) });
  if (route === "POST chat/send") {
    if (!body.text && !body.attachments) return send(400, { error: "`text` or `attachments` is required" });
    const old = sessions.find((s) => s.id === body.sessionId), agentId = body.agent ?? old.agentId, chatId = old?.chatId ?? `web-${Date.now()}`, id = old?.id ?? `${agentId}:local:web:${chatId}`, messageId = `m${++n}`;
    if (!old) sessions.push({ id, agentId, chatId, gatewayId: "local:web", updatedAt: Date.now(), kind: "private" });
    const busy = turns.find((t) => t.sessionId === id && t.status === "running");
    if (busy) busy.steered = body.text; else { const t = { id: `turn${++n}`, sessionId: id, agentId, chatId, messageId, prompt: body.text ?? "", reply: "", steps: [], status: "running", startedAt: Date.now(), toolCalls: 0, model: body.model, attachments: body.attachments?.map((f) => ({ name: f.filename, direction: "in", bytes: 3, mimeType: f.mimeType, kind: "file" })) }; turns.push(t); setTimeout(() => run(t), Number(process.env.LAG ?? 0)); }
    return send(200, { sessionId: id, chatId, messageId, agentId, text: body.text });
  }
  if (route === "POST stop") { const t = turns.find((x) => x.chatId === body.chatId && x.status === "running"); if (t) t.stop = true; return send(200, { stopped: t ? 1 : 0 }); }
  if (route === "GET chat/models") return send(200, { models: ["deepseek-v4-pro", "deepseek-v4-flash", "kimi-k3"] });
  if (a === "chat" && b === "choices") { const s = sessions.find((x) => x.id === (q.session ?? body.sessionId)); if (req.method === "POST") { s.pick = { ...s.pick, ...body }; } return send(200, { model: { own: "deepseek-v4-pro", ...(s?.pick?.model ? { chosen: s.pick.model } : {}) }, effort: { ...(s?.pick?.effort ? { chosen: s.pick.effort } : {}) }, efforts: ["low", "medium", "high", "xhigh", "max"] }); }
  if (a === "approvals" && !c) { const x = approvals.get(b); return x ? send(200, { approval: { ...x, r: undefined } }) : send(404, { error: "no such approval" }); }
  if (a === "approvals") { const x = approvals.get(b); if (!x || x.done) return send(409, { error: "not pending" }); x.done = true; x.r(c); return send(200, { ok: true, id: b, decision: c }); }
  if (route === "GET events") { const list = events.filter((e) => e.turnId === q.turn && e.seq > Number(q.since ?? 0)).slice(0, Number(q.limit ?? 1000)); return send(200, { version: "1.12", oldest: 1, latest: seq, events: list, next: list.at(-1)?.seq ?? 0 }); }
  if (route === "GET events/stream") { res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-store" }); res.write(`retry: 3000\n\nevent: hello\ndata: ${JSON.stringify({ version: "1.12", oldest: 1, latest: seq, epoch })}\n\n`); const last = Number(req.headers["last-event-id"] ?? (q.tail ? seq : 0)); res.write(`id: ${last}\n\n`); events.filter((e) => e.seq > last).forEach((e) => res.write(`id: ${e.seq}\ndata: ${JSON.stringify(e)}\n\n`)); watchers.add(res); req.on("close", () => watchers.delete(res)); res.on("close", () => watchers.delete(res)); return; }
  if (a === "__drop") { watchers.forEach((w) => w.end()); watchers.clear(); return send(200, {}); }
  if (route === "POST setup/agent") { if (agents.some((x) => x.id === body.id)) return send(400, { error: "taken" }); known.add(body); agents.push({ id: body.id, displayName: body.display_name, headline: body.headline, enabled: true, provider: body.provider, model: body.model, exec: body.allow_exec, auto: body.auto_on }); packs[body.id] = { "SOUL.md": body.system_prompt, "MEMORY.md": "" }; files[body.id] = {}; return send(200, { ok: true, id: body.id, provider: body.provider }); }
  if (a === "agents" && c === "files") { const name = parts[3]; if (req.method === "GET") return send(200, { content: packs[b][name] }); if (body.expected !== undefined && body.expected !== packs[b][name]) return send(409, { error: "changed", plain: "The agent changed this file meanwhile." }); packs[b][name] = body.content; return send(200, { ok: true, reloaded: true }); }
  if (route === "GET knowledge") return send(200, { collections: knowledge });
  if (route === "POST knowledge") { const k = { id: `k${++n}`, name: body.name, agents: body.agents, archived: false, docs: [] }; knowledge.push(k); return send(201, { collection: k }); }
  if (a === "knowledge") { const k = knowledge.find((x) => x.id === b); if (req.method === "POST") k.docs.push(...names.map((name) => ({ path: name, size: 2048, status: "indexed" }))); if (req.method === "DELETE") k.docs = k.docs.filter((d) => d.path !== path); return send(200, { documents: k.docs, saved: [], ok: true }); }
  if (a === "artifacts") {
    const text = files[agent]?.[path];
    if (b === "shares") { if (c === "revoke") { shares.splice(shares.findIndex((s) => s.id === body.id), 1); return send(200, { ok: true, link: null }); } if (req.method === "POST") { const l = { id: `s${++n}`, url: `https://contoh.test/s/artifacts/s${n}`, expiresAt: Date.now() + body.days * 864e5, password: !!body.password }; shares.push(l); return send(200, { ok: true, link: l }); } return send(200, { publicUrl: "https://contoh.test", days: [1, 7, 14], goes: {}, links: shares }); }
    if (text === undefined) return send(404, { error: "x", plain: "That artifact is not there." });
    if (b === "about") return send(200, { ok: true, title: /<title>(.*?)</.exec(text)?.[1] ?? /^# (.*)/m.exec(text)?.[1] ?? null, kind: kind(path), bytes: text.length, pages: folder(agent, path).map((x) => ({ path: x, kind: kind(x) })), sha256: sha(text), picture: null });
    if (b === "view" || b === "edit-view") { if (!/^[a-z0-9]{16,64}$/.test(body.channel)) return send(400, { error: "channel" }); const id = sha(`${Math.random()}`); tickets.set(id, { agent, path, how: b === "view" ? "preview" : "edit", channel: body.channel, shown: body.shown }); return send(200, { src: `/artifact/${id}/${path.split("/").at(-1)}` }); }
    if (b === "ids") return send(200, { ok: true, given: 0 });
    if (b === "text") { if (req.method === "GET") return send(200, { ok: true, text, sha256: sha(text), masked: false }); if (body.sha256 !== sha(text)) return send(409, { error: "changed", plain: "The agent changed this page meanwhile." }); files[agent][path] = body.text; return send(200, { ok: true, sha256: sha(body.text) }); }
    if (b === "sources") return send(200, path.includes("menu") ? { files: [{ path: "data/receipts.csv", rows: 3, columns: [], bytes: 9, there: true }], calculations: [{ id: "t", name: "Total", result: "Rp 17.000", how: "SUM(total)" }], problems: [] } : { files: [], calculations: [], problems: [] });
    if (b === "edit") { let now = text; for (const e of body.edits) { if (!now.includes(`data-mid='${e.id}'`) || !now.includes(e.before[0])) return send(409, { error: "changed meanwhile", plain: "The agent changed these words meanwhile." }); now = now.replace(e.before[0], e.after[0]); } files[agent][path] = now; return send(200, { ok: true, saved: body.edits.map((e) => e.id), sha256: sha(now), logged: true }); }
  }
  console.error("unknown route", route); send(404, { error: `no route ${route}` });
}).listen(PORT, "localhost", () => console.log(`Fake Nouride at http://localhost:${PORT}/ximora/ (open /sign-in first)`));
/** Chats from before: one in Telegram for each kind of agent, and one of an agent that wasn't made in the app. */
function past(agentId, gatewayId, chatId, title, prompt, reply) { const id = `${agentId}:${gatewayId}:${chatId}`, at = Date.now() - 9e6; sessions.push({ id, agentId, chatId, gatewayId, updatedAt: at, kind: "private", title }); turns.push({ id: `old-${id}`, sessionId: id, agentId, chatId, prompt, reply, steps: [], status: "done", startedAt: at, endedAt: at + 900, toolCalls: 0 }); }
past("ximora-warung", "telegram:main", "55", "Warung lewat Telegram", "ada soto?", "Ada, 17.000.");
past("nouva", "telegram:main", "56", "Utama lewat Telegram", "soto apa?", "Soto ayam.");
past("pustaka", "local:web", "web-1", "Obrolan pustaka", "resep soto?", "Ada di rak dua.");
// As many rows as one page holds, all newer than the shown chats, the way a busy hidden agent would have them.
for (let i = 0; i < 200; i++) sessions.push({ id: `pustaka:local:web:many-${i}`, agentId: "pustaka", chatId: `many-${i}`, gatewayId: "local:web", updatedAt: Date.now() + 9e6 + i, kind: "private", title: `Pustaka ${i}` });
/** Test only: a message that reaches an agent from elsewhere, not through this client. */
function elsewhere(id, prompt) { const s = sessions.find((x) => x.id === id), t = { id: `turn${++n}`, sessionId: id, agentId: s.agentId, chatId: s.chatId, gatewayId: s.gatewayId, messageId: `m${++n}`, prompt, reply: "", steps: [], status: "running", startedAt: Date.now(), toolCalls: 0 }; turns.push(t); void run(t); }
if (GATE) http.createServer((req, res) => { const back = new URL(new URL(req.url, LOGIN).searchParams.get("back") ?? "http://localhost/"); res.writeHead(200, { "content-type": "text/html" }); res.end(`<title>Fake Access</title><a id="sign-in" href="${back.origin}/__access?back=${encodeURIComponent(back.pathname)}">Masuk</a>`); }).listen(PORT + 1, "127.0.0.1");
