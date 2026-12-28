/**
 * The real engine: fills `State` from Nouride's Control API. It has to share an origin with Nouride, because Nouride
 * rejects requests from other origins, and signing in uses the dashboard session. Passwords never pass through here.
 *
 * A second gate stands in front, Cloudflare Access. An expired Access session answers 401 (because requests claim to be
 * XMLHttpRequest) or redirects to the login page. What tells it apart from Nouride's 401: Nouride always answers in JSON.
 */
import { EFFORTS, effortName, modelName, type Artifact, type Chat, type Engine, type Option, type Project, type RemoteArtifacts, type State, type Turn } from "./types";
import { Live, approvalOf, artifactId, cardsOf, greetingIn, turnOf } from "./reduce";
import { isChatApp, newProjectId, showsAgent } from "./shown";
import { follow as followStream } from "./stream";
import { tell, type Said } from "../words";
import type { Row, WireAgent, WireApproval, WireChoices, WireCollection, WireSession, WireTranscript } from "./wire";

const PINS = "ximora-pins";
const at = encodeURIComponent;
/** The limit for one upload through Cloudflare on the Free and Pro plans. */
const SEND_MAX = 100 * 1024 * 1024;
class Refused extends Error { constructor(readonly said: Said, readonly status: number) { super(typeof said === "string" ? said : said[0]); } }
/** The gate already shows its own screen, so there is nothing more to announce. */
class Shut extends Refused {}

/** `listed`: the agents that the deployment asks to show, from brand.json. */
export function nourideEngine(listed: Promise<string[]> = Promise.resolve([]), base = "/api/control"): Engine {
  let state: State = { chats: [], projects: [], artifacts: [], phase: "loading", main: { name: "", model: "" }, greetings: {}, models: {}, efforts: EFFORTS };
  let mainId = "", agents: WireAgent[] = [], extra: string[] = [], stream: ReturnType<typeof followStream> | undefined, tmp = 0;
  const subs = new Set<() => void>(), keys = new Map<string, WireSession>(), live = new Map<string, Live>(), replaying = new Map<string, Row[]>();
  const approvals = new Map<string, NonNullable<Turn["approval"]>>(), collections = new Map<string, string>(), sent = new Map<string, string>();
  const pinned = new Set<string>((() => { try { return JSON.parse(localStorage.getItem(PINS) ?? "[]") as string[]; } catch { return []; } })());

  const set = (patch: Partial<State>) => { state = { ...state, ...patch }; subs.forEach((f) => f()); };
  const editChat = (id: string, f: (c: Chat) => Chat) => set({ chats: state.chats.map((c) => (c.id === id ? f(c) : c)) });
  const editTurn = (id: string, turn: string, f: (t: Turn) => Turn) => editChat(id, (c) => ({ ...c, turns: c.turns.map((t) => (t.id === turn ? f(t) : t)) }));
  const editProject = (id: string, f: (p: Project) => Project) => set({ projects: state.projects.map((p) => (p.id === id ? f(p) : p)) });
  const agentOf = (projectId: string | null | undefined) => projectId ?? mainId;
  /** The main agent, the projects made here, and what brand.json lists. Every other agent stays in Nouride's own dashboard. */
  const shows = (agent: string) => showsAgent(agent, mainId, extra);
  /** One chat of each shown agent, whichever app it is in: only a way to ask for that agent's artifacts. */
  const doors = new Map<string, string>();

  /** Did Access or Nouride refuse? Both may answer 401. */
  async function doorOf(res: Response): Promise<"gate" | "login"> {
    if (res.type === "opaqueredirect") return "gate";
    const body = (await res.json().catch(() => null)) as { error?: unknown } | null;
    return body?.error === "unauthorized" ? "login" : "gate";
  }
  const shut = (phase: "gate" | "login") => { stream?.close(); stream = undefined; set({ phase, offline: false }); };
  async function call<T>(path: string, init?: { method?: string; json?: unknown; form?: FormData }): Promise<T> {
    let res: Response;
    if (init?.form) { let sum = 0; init.form.forEach((v) => { if (v instanceof File) sum += v.size; }); if (sum > SEND_MAX) throw new Refused(tell("The files are too large. At most 100 MB at a time."), 413); }
    try {
      res = await fetch(base + path, {
        method: init?.method ?? (init?.json !== undefined || init?.form ? "POST" : "GET"), credentials: "same-origin", redirect: "manual",
        headers: { "x-requested-with": "XMLHttpRequest", ...(init?.json !== undefined ? { "content-type": "application/json" } : {}) }, body: init?.form ?? (init?.json !== undefined ? JSON.stringify(init.json) : undefined),
      });
    } catch { throw new Refused(tell("Nouride can't be reached. Check the connection to the VPS."), 0); }
    if (res.type === "opaqueredirect" || res.status === 401) { const door = await doorOf(res); shut(door); throw new Shut(door === "gate" ? tell("The Access sign-in has expired.") : tell("The Nouride sign-in has expired."), 401); }
    const body = (await res.json().catch(() => null)) as (T & { plain?: string; error?: string }) | null;
    if (!res.ok || body === null) throw new Refused(body?.plain ?? body?.error ?? tell("Nouride answered {code}.", { code: res.status }), res.status);
    return body;
  }
  const reason = (e: unknown): Said => (e instanceof Refused ? e.said : e instanceof Error ? e.message : Array.isArray(e) ? (e as unknown as Said) : String(e));
  const notice = (e: unknown) => { if (!(e instanceof Shut)) set({ notice: reason(e) }); };
  /** Runs it, and says so when it fails. Nothing fails silently. */
  const attempt = async <T,>(work: () => Promise<T>): Promise<T | null> => { try { return await work(); } catch (e) { notice(e); return null; } };

  // ── lists ────────────────────────────────────────────────────────────────
  const keyOf = (r: { agentId: string; gatewayId: string; chatId: string }) => `${r.agentId}|${r.gatewayId}|${r.chatId}`;
  const chatOf = (s: WireSession): Chat => {
    const was = state.chats.find((c) => c.id === s.id);
    return { id: s.id, projectId: s.agentId === mainId ? null : s.agentId, title: s.title || "", updatedAt: s.updatedAt, pinned: pinned.has(s.id), busy: !!s.running, waiting: s.running ? was?.waiting : false, model: was?.model ?? "", effort: was?.effort ?? "", loaded: was?.loaded ?? false, turns: was?.turns ?? [], readOnly: was?.readOnly };
  };
  /** Asked per agent, so a busy hidden agent can't push the shown chats off the page that Nouride answers with. */
  async function sessionsOf(query: string): Promise<WireSession[]> {
    const lists = await Promise.all(agents.filter((a) => a.enabled && shows(a.id)).map((a) => call<{ sessions: WireSession[] }>(`/sessions?${query}&agent=${at(a.id)}`)));
    const all = lists.flatMap((l) => l.sessions).filter((s) => !s.kind || s.kind === "private");
    all.forEach((s) => { if (!doors.has(s.agentId)) doors.set(s.agentId, s.id); });
    return all.filter((s) => !isChatApp(s.gatewayId));
  }
  async function loadSessions() {
    const mine = await sessionsOf("limit=200");
    mine.forEach((s) => keys.set(keyOf(s), s));
    // A chat just created here may not have a row there yet.
    const fresh = state.chats.filter((c) => c.busy && !mine.some((s) => s.id === c.id));
    set({ chats: [...fresh, ...mine.map(chatOf)] });
  }
  let again: ReturnType<typeof setTimeout> | undefined;
  const loadSoon = () => { clearTimeout(again); again = setTimeout(() => void attempt(loadSessions), 400); };

  async function loadAgents() {
    const s = await call<{ orchestrator: string | null; agents: WireAgent[] }>("/status");
    extra = await listed;
    agents = s.agents;
    const main = agents.find((a) => a.id === s.orchestrator) ?? agents[0];
    mainId = main?.id ?? "";
    set({
      main: { name: main?.displayName ?? "Agent", model: main?.model ?? "" },
      projects: agents.filter((a) => a.enabled && a.id !== mainId && shows(a.id)).map((a) => {
        const was = state.projects.find((p) => p.id === a.id);
        return { instructions: "", notes: "", files: [], loaded: false, ...was, id: a.id, name: a.displayName, about: a.headline ?? "", model: a.model, updatedAt: a.activity?.lastWorkedAt ?? 0 };
      }),
    });
  }
  async function loadModels(projectId: string | null) {
    const agent = agentOf(projectId), key = projectId ?? "";
    if (state.models[key] || !agent) return;
    const [list, choices] = await Promise.all([call<{ models: string[] }>(`/chat/models?agent=${at(agent)}`), call<WireChoices>(`/chat/choices?agent=${at(agent)}`)]);
    const options: Option[] = choices.cli?.models.length ? choices.cli.models.map((m) => ({ id: m.value, name: m.name ?? modelName(m.value) })) : list.models.map((m) => ({ id: m, name: modelName(m), note: m }));
    const own = choices.model.own;
    set({ models: { ...state.models, [key]: own && !options.some((o) => o.id === own) ? [{ id: own, name: modelName(own), note: own }, ...options] : options }, efforts: choices.efforts.map((e) => ({ id: e, name: effortName(e) })) });
  }

  async function boot() {
    try {
      await call("/auth/me");
      await loadAgents();
      // The stream opens before the lists are fetched, so nothing slips by in between.
      await Promise.race([open(), new Promise((r) => setTimeout(r, 3000))]);
      await refresh();
      set({ phase: "ready" });
      void loadModels(null).catch(() => {});
    } catch (e) { if (!(e instanceof Shut)) { set({ phase: "down" }); notice(e); } }
  }

  // ── live stream ───────────────────────────────────────────────────────
  function open(): Promise<void> {
    stream?.close();
    let late: ReturnType<typeof setTimeout> | undefined;
    return new Promise((ready) => {
      const mine = followStream(`${base}/events/stream?frames=1&tail=1`, {
        row(row) { try { onRow(row); } catch (e) { console.error("unreadable row", row.kind, e); } },
        pulse(d) { const c = state.chats.find((x) => x.turns.some((t) => t.id === d.turnId)); if (c) editTurn(c.id, d.turnId, (t) => (t.status === "running" ? { ...t, now: d.line ?? d.text } : t)); },
        up(major) { clearTimeout(late); late = undefined; if (state.offline) set({ offline: false }); if (major !== "1") notice(tell("This Nouride uses a stream version that the app doesn't know yet. Some of the screen may be wrong.")); ready(); },
        // A brief drop isn't worth announcing.
        down() { late ??= setTimeout(() => { if (stream === mine) set({ offline: true }); }, 1500); },
        lost: () => void attempt(refresh),
        refused: async (res) => shut(await doorOf(res)),
      });
      stream = mine;
    });
  }
  /** Rebuilt from history, including an answer that is still running. */
  async function refresh() {
    await loadSessions();
    live.clear();
    await Promise.all(state.chats.filter((c) => c.loaded).map((c) => loadWhole(c.id)));
  }
  async function loadWhole(id: string) {
    await loadTurns(id);
    // A running turn isn't in history: `/live` names it, and its rows are read from the start.
    const { turn } = await call<{ turn: { id: string; status: string } | null }>(`/sessions/${at(id)}/live`);
    if (turn?.status === "running" && !live.has(turn.id)) await replay(id, undefined, turn.id);
  }
  const wake = () => { if (document.visibilityState !== "visible") return; if (state.phase === "ready") stream?.kick(); else if (state.phase === "login") void boot(); };
  document.addEventListener("visibilitychange", wake);
  window.addEventListener("online", wake);

  function onRow(row: Row) {
    if (!shows(row.agentId) || isChatApp(row.gatewayId)) return;
    const starts = row.kind === "turn" && row.data.phase === "start";
    let s = keys.get(keyOf(row));
    if (!s && starts && !row.data.via) {
      const id = String(row.data.sessionId ?? "");
      if (state.chats.some((c) => c.id === id)) keys.set(keyOf(row), (s = { id, agentId: row.agentId, gatewayId: row.gatewayId, chatId: row.chatId, updatedAt: row.at }));
      else loadSoon();
    }
    if (!s) return;
    const c = state.chats.find((x) => x.id === s.id);
    if (!c) return;
    if (!c.loaded) {
      if (row.kind === "turn" && !row.data.via) editChat(c.id, (x) => ({ ...x, busy: starts, waiting: false, updatedAt: row.at }));
      if (row.kind === "waiting") editChat(c.id, (x) => ({ ...x, waiting: true }));
      if (row.kind === "tool_done") editChat(c.id, (x) => (x.waiting ? { ...x, waiting: false } : x));
      return;
    }
    const held = replaying.get(row.turnId);
    if (held) { held.push(row); return; }
    let l = live.get(row.turnId);
    if (!l) {
      // Late rows from a finished turn (`usage`, `compact`) don't open a new turn.
      if (c.turns.some((t) => t.id === row.turnId && t.status !== "running")) return;
      if (!starts) { if (row.kind !== "usage" && row.kind !== "audit" && row.kind !== "context") void replay(c.id, row); return; }
      live.set(row.turnId, (l = new Live(row.turnId)));
    }
    if (l.take(row)) draw(c.id, l);
  }
  /** A turn whose start was missed: read its rows from the beginning, then continue with those that arrived meanwhile. */
  async function replay(chatId: string, first?: Row, turnId = first!.turnId) {
    if (replaying.has(turnId)) return;
    const held: Row[] = first ? [first] : [];
    replaying.set(turnId, held);
    const l = new Live(turnId);
    try {
      for (let since = 0; ; ) {
        const page = await call<{ events: Row[]; next: number }>(`/events?turn=${at(turnId)}&since=${since}&limit=1000`);
        page.events.forEach((r) => l.take(r));
        if (page.events.length < 1000) break;
        since = page.next;
      }
    } catch (e) { notice(e); }
    replaying.delete(turnId);
    held.forEach((r) => l.take(r));
    live.set(turnId, l);
    draw(chatId, l);
  }
  function draw(chatId: string, l: Live) {
    if (l.aside) return;
    const c = state.chats.find((x) => x.id === chatId);
    if (!c) return;
    const { steps, steers, pages, waits } = l.read(), cards = cardsOf(pages), running = l.status === "running";
    cards.forEach((a) => know(a.agent, a.path));
    // The bubble placed early while sending is replaced by the real turn.
    const early = c.turns.findIndex((t) => t.id === l.id || (t.id.startsWith("tmp-") && (sent.get(t.id) ? sent.get(t.id) === l.messageId : true)));
    const was = c.turns[early];
    if (waits && !approvals.has(waits)) void attempt(async () => { const { approval } = await call<{ approval: WireApproval }>(`/approvals/${at(waits)}`); approvals.set(waits, approvalOf(approval)); draw(chatId, l); });
    const turn: Turn = {
      ...was, id: l.id, prompt: l.prompt || was?.prompt || "", auto: l.auto && !was?.prompt, steps, steers: [...steers, ...(was?.steers ?? []).filter((x) => !steers.includes(x))], reply: l.reply, status: l.status, error: l.error, model: l.model || c.model,
      startedAt: l.startedAt, endedAt: l.endedAt, approval: (waits ? approvals.get(waits) : was?.approval?.answer ? was.approval : undefined), artifacts: cards.map(({ id }) => ({ id })), now: running ? was?.now : undefined,
    };
    const turns = early >= 0 ? c.turns.map((t, i) => (i === early ? turn : t)) : [...c.turns, turn];
    if (was) sent.delete(was.id);
    editChat(chatId, (x) => ({ ...x, turns, busy: running, waiting: !!waits && !turn.approval?.answer, updatedAt: l.endedAt ?? x.updatedAt }));
    if (!running) setTimeout(() => void attempt(async () => { await loadTurns(chatId); live.delete(l.id); loadSoon(); cards.forEach((a) => void loadArtifact(a.agent, a.path)); }), 250);
  }
  async function loadTurns(id: string) {
    const url = (f: string) => `${base}/sessions/${at(id)}/${f}`;
    const t = await call<WireTranscript>(`/sessions/${at(id)}/turns`);
    const earlier: Turn[] = [];
    for (const m of t.earlier) {
      if (m.role === "user") earlier.push({ id: `past-${earlier.length}`, prompt: m.content, steps: [], reply: "", status: "done", model: "", startedAt: m.timestamp ?? 0, endedAt: m.timestamp ?? 0 });
      else if (earlier.length) earlier.at(-1)!.reply += (earlier.at(-1)!.reply ? "\n\n" : "") + m.content;
    }
    const old = t.turns.map((x) => turnOf(x, url)).sort((a, b) => a.startedAt - b.startedAt);
    // Suggested replies that were already picked: the next message is exactly one of them.
    old.forEach((x, i) => { const next = old[i + 1]?.prompt; if (x.question && next && x.question.choices.includes(next)) x.question.picked = next; });
    t.turns.forEach((x) => cardsOf(x.steps.flatMap((s) => s.page ?? [])).forEach((a) => know(a.agent, a.path)));
    editChat(id, (c) => ({ ...c, loaded: true, readOnly: t.session ? !t.session.writable : false, turns: [...earlier, ...old, ...c.turns.filter((x) => (x.status === "running" || x.id.startsWith("tmp-")) && !old.some((o) => o.id === x.id))] }));
  }

  // ── artifacts ─────────────────────────────────────────────────────────────
  const q = (agent: string, path: string) => `agent=${at(agent)}&path=${at(path)}`;
  /** Known well enough for a card; the details follow. */
  function know(agent: string, path: string, name?: string) {
    const id = artifactId(agent, path);
    if (state.artifacts.some((a) => a.id === id)) return;
    const label = name ?? id.slice(id.indexOf(":") + 1).split("/").pop()!;
    set({ artifacts: [...state.artifacts, { id, projectId: agent === mainId ? null : agent, chatId: null, name: label.replace(/[-_]/g, " "), kind: "", versions: [], remote: { agent, path, pages: [{ path, kind: "html" }] } }] });
    void loadArtifact(agent, path);
  }
  async function loadArtifact(agent: string, path: string) {
    try {
      const a = await remote.about(agent, path), id = artifactId(agent, path);
      set({ artifacts: state.artifacts.map((x): Artifact => (x.id === id ? { ...x, name: a.title ?? x.name, kind: a.kind, remote: { agent, path: a.pages[0]?.path ?? path, pages: a.pages, sha: a.sha256, picture: a.picture ? `${base}/artifacts/picture?${q(agent, a.pages[0]?.path ?? path)}&v=${a.picture}` : undefined } } : x)) });
    } catch (e) { if (e instanceof Refused && e.status === 404) set({ artifacts: state.artifacts.filter((x) => x.id !== artifactId(agent, path)) }); }
  }
  /** Nouride lists artifacts through a chat, so one chat per agent is enough. */
  async function listArtifacts(agent: string) {
    const door = [...keys.values()].find((x) => x.agentId === agent)?.id ?? doors.get(agent);
    if (!door) return;
    const { choices } = await call<{ choices: { path: string; name: string }[] }>(`/sessions/${at(door)}/artifact`);
    choices.forEach((c) => know(agent, c.path, c.name));
  }
  const remote: RemoteArtifacts = {
    about: (a, p) => call(`/artifacts/about?${q(a, p)}`),
    view: async (agent, path, channel) => (await call<{ src: string }>("/artifacts/view", { json: { agent, path, channel } })).src,
    editView: async (agent, path, channel, shown) => (await call<{ src: string }>("/artifacts/edit-view", { json: { agent, path, channel, ...(shown ? { shown } : {}) } })).src,
    ids: async (agent, path) => { await call("/artifacts/ids", { json: { agent, path } }); },
    edit: async (agent, path, edits) => (await call<{ sha256: string }>("/artifacts/edit", { json: { agent, path, edits } })).sha256,
    text: (a, p) => call(`/artifacts/text?${q(a, p)}`),
    saveText: async (agent, path, text, sha256) => (await call<{ sha256: string }>("/artifacts/text", { json: { agent, path, text, sha256 } })).sha256,
    sources: (a, p) => call(`/artifacts/sources?${q(a, p)}`),
    shares: (a, p) => call(`/artifacts/shares?${q(a, p)}`),
    notice,
  };

  // ── projects ────────────────────────────────────────────────────────────────
  async function collectionOf(id: string, make: boolean): Promise<string | null> {
    if (collections.has(id)) return collections.get(id)!;
    const { collections: all } = await call<{ collections: WireCollection[] }>("/knowledge");
    let found = all.find((c) => !c.archived && c.agents?.length === 1 && c.agents[0] === id)?.id;
    if (!found && make) {
      const p = state.projects.find((x) => x.id === id);
      // The name could clash with another collection, so the agent's id is added.
      found = (await call<{ collection: WireCollection | null }>("/knowledge", { json: { name: `${p?.name ?? id} (${id})`.slice(0, 80), description: (p?.about ?? "").slice(0, 300), agents: [id] } })).collection?.id;
    }
    if (found) collections.set(id, found);
    return found ?? null;
  }
  async function loadFiles(id: string) {
    const col = await collectionOf(id, false);
    const docs = col ? (await call<{ documents: { path: string; size: number; status: "indexed" | "listed" | "unreadable" }[] }>(`/knowledge/${at(col)}/documents`)).documents : [];
    editProject(id, (p) => ({ ...p, files: docs.map((d) => ({ name: d.path, bytes: d.size, status: d.status })) }));
  }
  const file = async (agent: string, name: string) => (await call<{ content: string }>(`/agents/${at(agent)}/files/${name}`)).content;
  /** Saved only if the file is still as it was when opened: the agent writes MEMORY.md too. */
  const save = (agent: string, name: string, content: string, expected: string) => call(`/agents/${at(agent)}/files/${name}`, { json: { content, expected } });

  const engine: Engine = {
    prototype: false, remote, retry: () => { set({ phase: "loading" }); void boot(); },
    get: () => state,
    subscribe: (f) => { subs.add(f); return () => { subs.delete(f); }; },
    dismiss: () => set({ notice: undefined }),
    openChat(id) {
      const c = state.chats.find((x) => x.id === id);
      if (!c) return;
      void loadModels(c.projectId).catch(() => {});
      if (!c.loaded) void attempt(() => loadWhole(id));
      void attempt(async () => { const x = await call<WireChoices>(`/chat/choices?session=${at(id)}`); editChat(id, (y) => ({ ...y, model: x.model.chosen ?? x.model.own, effort: x.effort.chosen ?? x.effort.own ?? "" })); });
    },
    greet(projectId) {
      const agent = agentOf(projectId), key = projectId ?? "";
      if (!agent) return set({ greetings: { ...state.greetings, [key]: "" } });
      // Without an answer the app's own words will do, so a failure stays quiet and leaves what is already known.
      void file(agent, "IDENTITY.md").then(greetingIn, () => state.greetings[key] ?? "").then((g) => { if (g !== state.greetings[key]) set({ greetings: { ...state.greetings, [key]: g } }); });
    },
    openProject(id) {
      void loadModels(id).catch(() => {});
      void attempt(async () => {
        const [instructions, notes] = await Promise.all([file(id, "SOUL.md"), file(id, "MEMORY.md")]);
        editProject(id, (p) => ({ ...p, instructions, notes, loaded: true }));
        await loadFiles(id);
      });
      void attempt(() => listArtifacts(id));
    },
    openGallery: () => void attempt(async () => { for (const a of agents) if (a.enabled && shows(a.id)) await listArtifacts(a.id); }),
    async search(text) {
      const found = await attempt(() => sessionsOf(`limit=50&q=${at(text)}`));
      found?.forEach((s) => keys.set(keyOf(s), s));
      const older = found?.filter((s) => !state.chats.some((c) => c.id === s.id)) ?? [];
      if (older.length) set({ chats: [...state.chats, ...older.map(chatOf)] });
      return found ? found.map((s) => s.id) : null;
    },

    async send(chatId, input) {
      const agent = agentOf(input.projectId), old = chatId ? state.chats.find((c) => c.id === chatId) : undefined;
      const text = [input.text, input.pointed?.detail].filter(Boolean).join("\n\n");
      const steering = !!old?.busy, early = `tmp-${++tmp}`;
      const turn: Turn = { id: early, prompt: text, files: input.files?.map(({ name, bytes }) => ({ name, bytes })), steps: [], reply: "", status: "running", model: old?.model ?? "", startedAt: Date.now() };
      if (old) editChat(old.id, (c) => (steering ? { ...c, turns: c.turns.map((t, i) => (i === c.turns.length - 1 ? { ...t, steers: [...(t.steers ?? []), text] } : t)) } : { ...c, busy: true, updatedAt: Date.now(), turns: [...c.turns, turn] }));
      try {
        let attachments: { path: string; mimeType: string; filename: string }[] | undefined;
        const files = input.files?.flatMap((f) => f.file ?? []);
        if (files?.length) {
          const form = new FormData();
          files.forEach((f) => form.append("files", f));
          attachments = (await call<{ files: { path: string; name: string; mimeType: string }[] }>("/chat/upload", { form })).files.map((f) => ({ path: f.path, mimeType: f.mimeType, filename: f.name }));
        }
        // The open chat is registered first, so its first rows don't slip by.
        const r = await call<{ sessionId: string; chatId: string; messageId: string; agentId: string }>("/chat/send", { json: { ...(text ? { text } : {}), ...(attachments ? { attachments } : {}), ...(old ? { sessionId: old.id } : { agent, ...(input.model ? { model: input.model } : {}), ...(input.effort ? { effort: input.effort } : {}) }) } });
        if (!steering) sent.set(early, r.messageId);
        if (!old) {
          const base = agents.find((a) => a.id === agent);
          await adopt({ id: r.sessionId, agentId: r.agentId, chatId: r.chatId, projectId: input.projectId ?? null, model: input.model ?? base?.model ?? "", effort: input.effort ?? base?.effort ?? "", turn, title: input.text });
        }
        return r.sessionId;
      } catch (e) {
        notice(e);
        if (old) editChat(old.id, (c) => ({ ...c, busy: steering, turns: steering ? c.turns.map((t, i) => (i === c.turns.length - 1 ? { ...t, steers: t.steers?.slice(0, -1) } : t)) : c.turns.filter((t) => t.id !== early) }));
        return null;
      }
    },
    stop(id) { const s = [...keys.values()].find((x) => x.id === id); if (s) void attempt(() => call("/stop", { json: { chatId: s.chatId, gateway: s.gatewayId, agent: s.agentId } })); },
    answer(id, approvalId, decision) {
      const mark = (answer?: typeof decision) => { const a = approvals.get(approvalId); if (a) approvals.set(approvalId, { ...a, answer }); editChat(id, (c) => ({ ...c, waiting: !answer, turns: c.turns.map((t) => (t.approval?.id === approvalId ? { ...t, approval: { ...t.approval, answer } } : t)) })); };
      mark(decision);
      void attempt(async () => { try { await call(`/approvals/${at(approvalId)}/${decision}`, { method: "POST" }); } catch (e) { if (e instanceof Refused && e.status === 409) throw new Refused(tell("That approval was already answered, or it expired."), 409); mark(undefined); throw e; } });
    },
    choose(id, choice) {
      const t = state.chats.find((c) => c.id === id)?.turns.at(-1);
      if (t?.question) editTurn(id, t.id, (x) => ({ ...x, question: { ...x.question!, picked: choice } }));
      void engine.send(id, { text: choice });
    },
    setModel(id, model, effort) {
      const was = state.chats.find((c) => c.id === id);
      if (!was) return;
      editChat(id, (c) => ({ ...c, model, effort }));
      void attempt(async () => { try { await call("/chat/choices", { json: { sessionId: id, ...(model !== was.model ? { model } : {}), ...(effort !== was.effort ? { effort } : {}) } }); } catch (e) { editChat(id, (c) => ({ ...c, model: was.model, effort: was.effort })); throw e; } });
    },
    deleteChat: (id) => void attempt(async () => { await call(`/sessions/${at(id)}`, { method: "DELETE" }); set({ chats: state.chats.filter((c) => c.id !== id) }); }),
    pin(id) { if (!pinned.delete(id)) pinned.add(id); try { localStorage.setItem(PINS, JSON.stringify([...pinned])); } catch { /* that's fine */ } editChat(id, (c) => ({ ...c, pinned: pinned.has(id) })); },

    async createProject({ name, about, instructions, model, exec }) {
      const id = newProjectId(name, new Set(agents.map((a) => a.id)));
      return attempt(async () => {
        const provider = agents.find((a) => a.id === mainId)?.provider;
        // Automatic approval is always off: any command from a new project still asks first.
        const made = await call<{ id: string }>("/setup/agent", { json: { id, display_name: name, headline: about.slice(0, 150), system_prompt: instructions, model, ...(provider ? { provider } : {}), allow_exec: exec, auto_on: false } });
        await loadAgents();
        await collectionOf(made.id, true).catch((e) => notice(tell("The project is ready, but its place for files isn't yet: {reason}", { reason: reason(e) })));
        return made.id;
      });
    },
    updateProject: (id, patch) => void attempt(async () => {
      const p = state.projects.find((x) => x.id === id)!;
      if (patch.instructions !== undefined) await save(id, "SOUL.md", patch.instructions, p.instructions);
      if (patch.name !== undefined) await call(`/agents/${at(id)}/name`, { json: { name: patch.name } });
      if (patch.about !== undefined) await call(`/agents/${at(id)}/headline`, { json: { headline: patch.about } });
      if (patch.model !== undefined) await call(`/agents/${at(id)}/model`, { json: { provider: agents.find((a) => a.id === id)?.provider, model: patch.model } });
      editProject(id, (x) => ({ ...x, ...patch }));
    }),
    setNotes: (id, notes) => void attempt(async () => { await save(id, "MEMORY.md", notes, state.projects.find((x) => x.id === id)!.notes); editProject(id, (p) => ({ ...p, notes })); }),
    addFiles: (id, files) => void attempt(async () => {
      const real = files.flatMap((f) => f.file ?? []);
      if (!real.length) return;
      const form = new FormData();
      real.forEach((f) => form.append("files", f));
      const col = await collectionOf(id, true);
      if (!col) throw new Refused(tell("The place for the project's files couldn't be made."), 0);
      await call(`/knowledge/${at(col)}/documents`, { form });
      await loadFiles(id);
    }),
    removeFile: (id, name) => void attempt(async () => { const col = await collectionOf(id, false); if (col) await call(`/knowledge/${at(col)}/documents?path=${at(name)}`, { method: "DELETE" }); await loadFiles(id); }),

    share: (id, days, password) => void attempt(async () => {
      const r = state.artifacts.find((a) => a.id === id)!.remote!;
      const { link } = await call<{ link: { id: string; url: string; expiresAt: number; password: boolean } }>("/artifacts/shares", { json: { agent: r.agent, path: r.path, days, ...(password ? { password } : {}) } });
      set({ artifacts: state.artifacts.map((a) => (a.id === id ? { ...a, share: { id: link.id, url: link.url, until: link.expiresAt, password: link.password } } : a)) });
    }),
    unshare: (id) => void attempt(async () => { const a = state.artifacts.find((x) => x.id === id); if (a?.share?.id) await call("/artifacts/shares/revoke", { json: { id: a.share.id } }); set({ artifacts: state.artifacts.map((x) => (x.id === id ? { ...x, share: undefined } : x)) }); }),
    revoke: (id, link) => void attempt(async () => { await call("/artifacts/shares/revoke", { json: { id: link } }); set({ artifacts: state.artifacts.map((x) => (x.id === id ? { ...x, share: undefined } : x)) }); }),
    saveEdit() {}, restore() {}, reset() {},
  };

  /** A new chat: its local gateway is only known from its first row or from the list, so it is read from the list. */
  async function adopt(n: { id: string; agentId: string; chatId: string; projectId: string | null; model: string; effort: string; turn: Turn; title: string }) {
    set({ chats: [{ id: n.id, projectId: n.projectId, title: n.title.slice(0, 60), updatedAt: Date.now(), pinned: false, busy: true, loaded: true, model: n.model, effort: n.effort, turns: [n.turn] }, ...state.chats.filter((c) => c.id !== n.id)] });
    const { turn } = await call<{ turn: { id: string; status: string } | null }>(`/sessions/${at(n.id)}/live`);
    const { sessions } = await call<{ sessions: WireSession[] }>(`/sessions?limit=20&agent=${at(n.agentId)}`);
    const s = sessions.find((x) => x.id === n.id);
    if (s) keys.set(keyOf(s), s);
    if (turn) await replay(n.id, undefined, turn.id);
    else if (!s) loadSoon();
  }

  void boot();
  return engine;
}
