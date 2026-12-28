import { useEffect, useState } from "preact/hooks";
import { Ellipsis, Folder, Map as MapIcon, PanelLeft, Pin, Search, Shapes, SquarePen, Trash2, X } from "lucide-preact";
import type { Chat, Engine, FileRef, Pointed } from "../engine/types";
import { brand } from "../brand";
import { language, onLanguage, say, t } from "../words";
import { LanguageButton } from "./LanguageButton";
import { Mark, Mascot, Pop, Tile, ago, go, keepPlace, route, titleOf, useStore } from "./bits";
import { ArtifactPanel } from "./ArtifactPanel";
import { RemotePanel } from "./RemotePanel";
import { ChatView } from "./Chat";
import { Composer } from "./Composer";
import { FeatureMap } from "./FeatureMap";
import { ArtifactsPage, ProjectPage, ProjectsPage } from "./Projects";

/** Parts that only exist in the prototype aren't downloaded in the real client. */
const PROTO = import.meta.env.MODE !== "nouride";
const START = ["Bikin kalkulator buat bagi tagihan makan bareng", "Bersihin log lama di server", "Rencana liburan akhir tahun"];
const onHash = (f: () => void) => { addEventListener("hashchange", f); return () => removeEventListener("hashchange", f); }, hash = () => location.hash;

export function App({ engine }: { engine: Engine }) {
  const state = useStore(engine.subscribe, engine.get);
  // Everything below is drawn again when the language changes, and nothing you were typing is lost.
  useStore(onLanguage, language);
  const { at, openId } = route(useStore(onHash, hash));
  const [drawer, setDrawer] = useState(false), [side, setSide] = useState(true), [wide, setWide] = useState(false);
  const [version, setVersion] = useState<number>(), [pointed, setPointed] = useState<Pointed>();

  const chat = state.chats.find((c) => c.id === at), art = state.artifacts.find((a) => a.id === openId);
  const project = at.startsWith("proyek-") ? state.projects.find((p) => p.id === at.slice(7)) : undefined;
  useEffect(() => { setDrawer(false); }, [at, openId]);
  useEffect(() => { setPointed(undefined); }, [at]);
  useEffect(() => { setVersion(undefined); setWide(false); }, [openId]);
  useEffect(() => { const esc = (e: KeyboardEvent) => { if (e.key === "Escape") setDrawer(false); }; addEventListener("keydown", esc); return () => removeEventListener("keydown", esc); }, []);

  const show = (id: string, v?: number) => { const a = state.artifacts.find((x) => x.id === id); setVersion(v === undefined || v === a?.versions.at(-1)?.n ? undefined : v); if (openId !== id) go(at, id); };
  const home = !chat && !project && !["proyek", "artifacts", "peta", "lihat"].includes(at);
  const title = (chat && titleOf(chat)) ?? project?.name ?? { proyek: t("Projects"), artifacts: t("Artifacts"), peta: "Peta fitur" }[at] ?? "";
  const inProject = chat && state.projects.find((p) => p.id === chat.projectId);

  if (state.phase !== "ready") return <Door state={state.phase} engine={engine} />;
  const panel = art && { a: art, engine, wide, onWide: () => setWide(!wide), onClose: () => go(at === "lihat" ? "artifacts" : at), onPoint: chat && ((l: Pointed) => { setPointed(l); setWide(false); if (matchMedia("(max-width: 899px)").matches) go(at); }) };
  return (
    <div className={`app ${side ? "" : "noside"} ${art ? "split" : ""} ${wide ? "wide" : ""}`}>
      {drawer && <button type="button" className="scrim" aria-label={t("Close menu")} onClick={() => setDrawer(false)} />}
      <Sidebar chats={state.chats} engine={engine} at={at} open={drawer} onHide={() => { setDrawer(false); setSide(false); }} />
      <main>
        <header className={home ? "top bare" : "top"}>
          <button type="button" className="icon opener" aria-label={t("Open menu")} title={t("Open menu")} onClick={() => { setSide(true); setDrawer(true); }}><PanelLeft size={21} /></button>
          <div className="where">{inProject && <button type="button" onClick={() => go(`proyek-${inProject.id}`)}>{inProject.name}</button>}<b>{title}</b></div>
          {!home && <button type="button" className="icon opener" aria-label={t("New chat")} title={t("New chat")} onClick={() => go("")}><SquarePen size={20} /></button>}
          {chat && <Pop label={t("Chat menu")} className="icon" align="right" button={<Ellipsis size={21} />}>{(close) => <ChatMenu chat={chat} engine={engine} close={close} gone={() => go("")} />}</Pop>}
        </header>
        {state.offline && <p className="offline" role="status"><Mascot is="offline" size={44} />{t("Reconnecting. What is already here can still be read.")}</p>}
        {chat ? <ChatView key={chat.id} chat={chat} engine={engine} open={art?.id} onOpen={show} pointed={pointed} onUnpoint={() => setPointed(undefined)} />
          : project ? <div className="scroll"><ProjectPage key={project.id} engine={engine} project={project} /></div>
          : at === "proyek" ? <div className="scroll"><ProjectsPage engine={engine} /></div>
          : at === "artifacts" || at === "lihat" ? <div className="scroll"><ArtifactsPage engine={engine} /></div>
          : PROTO && at === "peta" ? <div className="scroll"><FeatureMap engine={engine} /></div>
          : <Home engine={engine} />}
      </main>
      {panel && (panel.a.remote ? <RemotePanel key={panel.a.id} {...panel} place={panel.a.remote} /> : PROTO && <ArtifactPanel key={panel.a.id} {...panel} version={version} onVersion={setVersion} />)}
      {state.notice && <div className="notice" role="alert"><p>{say(state.notice)}</p><button type="button" className="icon small" aria-label={t("Dismiss notice")} onClick={engine.dismiss}><X size={18} /></button></div>}
    </div>
  );
}

function Door({ state, engine }: { state: "loading" | "gate" | "login" | "down"; engine: Engine }) {
  const again = () => (engine.retry ? engine.retry() : location.reload());
  return (
    <div className="door">{state === "down" ? <Mascot is="offline" size={132} /> : <Mark size={56} />}
      {state === "loading" ? <p>{t("Connecting to Nouride…")}</p>
        // A full page reload, because Access only takes page navigations to its login.
        : state === "gate" ? <><h1>{t("Sign in through Cloudflare again")}</h1><p>{t("The Access sign-in has expired. Anything you haven't sent is still kept on this device.")}</p><div className="acts"><button type="button" className="main" onClick={() => { keepPlace(); location.reload(); }}>{t("Sign in again")}</button></div></>
        : state === "login" ? <><h1>{t("Sign in to Nouride first")}</h1><p>{t("{name} uses the Nouride dashboard sign-in. Once you're in, come back to this page.", { name: brand.name })}</p><div className="acts"><a className="chip solid" href="/dashboard/login" target="_blank" rel="noreferrer">{t("Open the sign-in page")}</a><button type="button" onClick={again}>{t("I've signed in")}</button></div></>
        : <><h1>{t("Nouride isn't answering")}</h1><p>{t("Check that the VPS and its tunnel are running, or this device's internet.")}</p><div className="acts"><button type="button" className="main" onClick={again}>{t("Try again")}</button></div></>}
    </div>
  );
}

function ChatMenu({ chat, engine, close, gone }: { chat: Chat; engine: Engine; close(): void; gone?(): void }) {
  const [sure, setSure] = useState(false);
  return (<>
    <button type="button" className="row" onClick={() => { engine.pin(chat.id); close(); }}><Pin size={18} /><span><b>{chat.pinned ? t("Unpin") : t("Pin")}</b></span></button>
    <button type="button" className="row danger" onClick={() => { if (!sure) return setSure(true); close(); gone?.(); engine.deleteChat(chat.id); }}><Trash2 size={18} /><span><b>{sure ? t("Yes, delete it") : t("Delete chat")}</b></span></button>
  </>);
}

function Home({ engine }: { engine: Engine }) {
  const { projects, main, models, efforts, greetings } = engine.get();
  const [pid, setPid] = useState<string | null>(null), [pick, setPick] = useState<{ model?: string; effort?: string }>({});
  const project = projects.find((p) => p.id === pid), own = project?.model ?? main.model;
  // What an agent says is its own to decide. The app only has a neutral line, for an agent without a greeting.
  const greeting = greetings[pid ?? ""];
  useEffect(() => engine.greet(pid), [pid, main.name]);
  const send = (text: string, files: FileRef[] = []) => void engine.send(null, { text, files, projectId: pid, ...pick }).then((id) => id && go(id));
  const pickProject = (id: string | null) => { setPid(id); setPick({}); if (id) engine.openProject(id); };
  return (
    <div className="scroll home">
      <div className="awning"><Tile seed="main" scale={56} /></div>
      <div className="col">
        <div className="hello"><Mascot is="hello" size={96} /><h1 style={greeting === undefined ? { visibility: "hidden" } : undefined}>{greeting || t("Where shall we start?")}</h1></div>
        <Composer id="new" placeholder={t("Write anything")} models={models[pid ?? ""] ?? []} efforts={efforts} prototype={engine.prototype} model={pick.model ?? own} effort={pick.effort ?? (engine.prototype ? "medium" : "")} onModel={(m, e) => setPick({ ...(m !== own ? { model: m } : {}), ...(e ? { effort: e } : {}) })} onSend={(o) => send(o.text, o.files)}
          project={project} projects={projects} onProject={pickProject} />
        {engine.prototype && <><ul className="starts">{START.map((s) => <li key={s}><button type="button" onClick={() => send(s)}>{s}</button></li>)}</ul>
        <p className="fine">Prototipe dengan data contoh, belum nyambung ke Nouride. <a href="#peta">Lihat apa yang sudah bisa disambung</a></p></>}
      </div>
    </div>
  );
}

function Sidebar({ chats, engine, at, open, onHide }: { chats: Chat[]; engine: Engine; at: string; open: boolean; onHide(): void }) {
  const [q, setQ] = useState("");
  const { projects } = engine.get();
  // Nouride searches inside chats that aren't open yet; while waiting, what is already here is filtered locally.
  const [hits, setHits] = useState<string[] | null>(null), term = q.trim().toLowerCase();
  useEffect(() => { setHits(null); if (!term) return; let on = true; const t = setTimeout(() => void engine.search(term).then((r) => { if (on) setHits(r); }), 300); return () => { on = false; clearTimeout(t); }; }, [term]);
  const found = [...chats].sort((a, b) => b.updatedAt - a.updatedAt).filter((c) => hits?.includes(c.id) || `${titleOf(c)} ${c.turns.map((t) => `${t.prompt} ${t.reply}`).join(" ")}`.toLowerCase().includes(term));
  const row = (c: Chat) => {
    const last = c.turns.at(-1), work = c.busy ?? last?.status === "running", wait = c.waiting || (work && last?.approval && !last.approval.answer);
    return (
      <li key={c.id} aria-current={c.id === at ? "page" : undefined}><button type="button" onClick={() => go(c.id)}><span>{titleOf(c)}</span><small>{wait ? t("Needs your approval") : work ? t("Working") : projects.find((p) => p.id === c.projectId)?.name ?? ago(c.updatedAt)}</small></button>
        <Pop label={t("Menu for {title}", { title: titleOf(c) })} className="icon small" align="right" button={<Ellipsis size={18} />}>{(close) => <ChatMenu chat={c} engine={engine} close={close} gone={c.id === at ? () => go("") : undefined} />}</Pop></li>
    );
  };
  const pinned = found.filter((c) => c.pinned), rest = found.filter((c) => !c.pinned);
  return (
    <nav className={`side ${open ? "open" : ""}`} aria-label={t("Main menu")}>
      <div className="brand"><Mark /><b>{brand.name}</b><LanguageButton /><button type="button" className="icon" aria-label={t("Hide menu")} title={t("Hide menu")} onClick={onHide}><PanelLeft size={20} /></button></div>
      <button type="button" className="new" onClick={() => go("")}><SquarePen size={18} />{t("New chat")}</button>
      <button type="button" className="nav" aria-current={at.startsWith("proyek") ? "page" : undefined} onClick={() => go("proyek")}><Folder size={19} />{t("Projects")}</button>
      <button type="button" className="nav" aria-current={at === "artifacts" || at === "lihat" ? "page" : undefined} onClick={() => go("artifacts")}><Shapes size={19} />{t("Artifacts")}</button>
      <div className="find"><Search size={17} /><input id="search-chats" type="search" placeholder={t("Search chats")} aria-label={t("Search chats")} value={q} onInput={(e) => setQ(e.currentTarget.value)} />{q && <button type="button" aria-label={t("Clear search")} onClick={() => setQ("")}><X size={16} /></button>}</div>
      <div className="chats">
        {pinned.length > 0 && <><h2>{t("Pinned")}</h2><ul>{pinned.map(row)}</ul></>}
        {rest.length > 0 && <><h2>{t("Recent")}</h2><ul>{rest.map(row)}</ul></>}
        {!found.length && (q ? <p>{t("Nothing found. Try other words.")}</p> : <div className="nothing"><Mascot is="empty" size={84} /><p>{t("No chats yet.")}</p></div>)}
      </div>
      {engine.prototype && <button type="button" className="nav foot" aria-current={at === "peta" ? "page" : undefined} onClick={() => go("peta")}><MapIcon size={19} />Peta fitur</button>}
    </nav>
  );
}
