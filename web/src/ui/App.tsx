import { useEffect, useState } from "preact/hooks";
import { Ellipsis, Folder, Map as MapIcon, PanelLeft, Pin, Search, Shapes, SquarePen, Trash2, X } from "lucide-preact";
import type { Chat, Engine, FileRef, Pointed } from "../engine/types";
import { brand } from "../brand";
import { Mark, Mascot, Pop, Tile, ago, go, keepPlace, route, useStore } from "./bits";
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
  const title = chat?.title ?? project?.name ?? { proyek: "Proyek", artifacts: "Artifacts", peta: "Peta fitur" }[at] ?? "";
  const inProject = chat && state.projects.find((p) => p.id === chat.projectId);

  if (state.phase !== "ready") return <Door state={state.phase} engine={engine} />;
  const panel = art && { a: art, engine, wide, onWide: () => setWide(!wide), onClose: () => go(at === "lihat" ? "artifacts" : at), onPoint: chat && ((l: Pointed) => { setPointed(l); setWide(false); if (matchMedia("(max-width: 899px)").matches) go(at); }) };
  return (
    <div className={`app ${side ? "" : "noside"} ${art ? "split" : ""} ${wide ? "wide" : ""}`}>
      {drawer && <button type="button" className="scrim" aria-label="Tutup menu" onClick={() => setDrawer(false)} />}
      <Sidebar chats={state.chats} engine={engine} at={at} open={drawer} onHide={() => { setDrawer(false); setSide(false); }} />
      <main>
        <header className={home ? "top bare" : "top"}>
          <button type="button" className="icon opener" aria-label="Buka menu" title="Buka menu" onClick={() => { setSide(true); setDrawer(true); }}><PanelLeft size={21} /></button>
          <div className="where">{inProject && <button type="button" onClick={() => go(`proyek-${inProject.id}`)}>{inProject.name}</button>}<b>{title}</b></div>
          {!home && <button type="button" className="icon opener" aria-label="Obrolan baru" title="Obrolan baru" onClick={() => go("")}><SquarePen size={20} /></button>}
          {chat && <Pop label="Menu obrolan" className="icon" align="right" button={<Ellipsis size={21} />}>{(close) => <ChatMenu chat={chat} engine={engine} close={close} gone={() => go("")} />}</Pop>}
        </header>
        {state.offline && <p className="offline" role="status"><Mascot is="offline" size={44} />Lagi nyambung lagi. Yang sudah ada tetap bisa dibaca.</p>}
        {chat ? <ChatView key={chat.id} chat={chat} engine={engine} open={art?.id} onOpen={show} pointed={pointed} onUnpoint={() => setPointed(undefined)} />
          : project ? <div className="scroll"><ProjectPage key={project.id} engine={engine} project={project} /></div>
          : at === "proyek" ? <div className="scroll"><ProjectsPage engine={engine} /></div>
          : at === "artifacts" || at === "lihat" ? <div className="scroll"><ArtifactsPage engine={engine} /></div>
          : PROTO && at === "peta" ? <div className="scroll"><FeatureMap engine={engine} /></div>
          : <Home engine={engine} />}
      </main>
      {panel && (panel.a.remote ? <RemotePanel key={panel.a.id} {...panel} place={panel.a.remote} /> : PROTO && <ArtifactPanel key={panel.a.id} {...panel} version={version} onVersion={setVersion} />)}
      {state.notice && <div className="notice" role="alert"><p>{state.notice}</p><button type="button" className="icon small" aria-label="Tutup kabar" onClick={engine.dismiss}><X size={18} /></button></div>}
    </div>
  );
}

function Door({ state, engine }: { state: "loading" | "gate" | "login" | "down"; engine: Engine }) {
  const again = () => (engine.retry ? engine.retry() : location.reload());
  return (
    <div className="door">{state === "down" ? <Mascot is="offline" size={132} /> : <Mark size={56} />}
      {state === "loading" ? <p>Lagi nyambung ke Nouride…</p>
        // A full page reload, because Access only takes page navigations to its login.
        : state === "gate" ? <><h1>Masuk lagi lewat Cloudflare</h1><p>Login Access-nya habis. Tulisan yang belum terkirim tetap tersimpan di perangkat ini.</p><div className="acts"><button type="button" className="main" onClick={() => { keepPlace(); location.reload(); }}>Masuk lagi</button></div></>
        : state === "login" ? <><h1>Masuk dulu ke Nouride</h1><p>{brand.name} pakai login dashboard Nouride. Habis masuk, balik ke halaman ini.</p><div className="acts"><a className="chip solid" href="/dashboard/login" target="_blank" rel="noreferrer">Buka halaman masuk</a><button type="button" onClick={again}>Aku sudah masuk</button></div></>
        : <><h1>Nouride nggak menjawab</h1><p>Cek apakah VPS dan tunnel-nya nyala, atau internet di perangkat ini.</p><div className="acts"><button type="button" className="main" onClick={again}>Coba lagi</button></div></>}
    </div>
  );
}

function ChatMenu({ chat, engine, close, gone }: { chat: Chat; engine: Engine; close(): void; gone?(): void }) {
  const [sure, setSure] = useState(false);
  return (<>
    <button type="button" className="row" onClick={() => { engine.pin(chat.id); close(); }}><Pin size={18} /><span><b>{chat.pinned ? "Lepas sematan" : "Sematkan"}</b></span></button>
    <button type="button" className="row danger" onClick={() => { if (!sure) return setSure(true); close(); gone?.(); engine.deleteChat(chat.id); }}><Trash2 size={18} /><span><b>{sure ? "Yakin, hapus" : "Hapus obrolan"}</b></span></button>
  </>);
}

function Home({ engine }: { engine: Engine }) {
  const { projects, main, models, efforts } = engine.get();
  const [pid, setPid] = useState<string | null>(null), [pick, setPick] = useState<{ model?: string; effort?: string }>({});
  const project = projects.find((p) => p.id === pid), own = project?.model ?? main.model;
  const send = (text: string, files: FileRef[] = []) => void engine.send(null, { text, files, projectId: pid, ...pick }).then((id) => id && go(id));
  const pickProject = (id: string | null) => { setPid(id); setPick({}); if (id) engine.openProject(id); };
  return (
    <div className="scroll home">
      <div className="awning"><Tile seed="main" scale={56} /></div>
      <div className="col">
        <div className="hello"><Mascot is="hello" size={96} /><h1>Bismillah, mulai dari mana?</h1></div>
        <Composer id="new" placeholder="Tulis apa aja" models={models[pid ?? ""] ?? []} efforts={efforts} prototype={engine.prototype} model={pick.model ?? own} effort={pick.effort ?? (engine.prototype ? "medium" : "")} onModel={(m, e) => setPick({ ...(m !== own ? { model: m } : {}), ...(e ? { effort: e } : {}) })} onSend={(o) => send(o.text, o.files)}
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
  const found = [...chats].sort((a, b) => b.updatedAt - a.updatedAt).filter((c) => hits?.includes(c.id) || `${c.title} ${c.turns.map((t) => `${t.prompt} ${t.reply}`).join(" ")}`.toLowerCase().includes(term));
  const row = (c: Chat) => {
    const last = c.turns.at(-1), work = c.busy ?? last?.status === "running", wait = c.waiting || (work && last?.approval && !last.approval.answer);
    return (
      <li key={c.id} aria-current={c.id === at ? "page" : undefined}><button type="button" onClick={() => go(c.id)}><span>{c.title}</span><small>{wait ? "Nunggu izinmu" : work ? "Lagi kerja" : projects.find((p) => p.id === c.projectId)?.name ?? ago(c.updatedAt)}</small></button>
        <Pop label={`Menu ${c.title}`} className="icon small" align="right" button={<Ellipsis size={18} />}>{(close) => <ChatMenu chat={c} engine={engine} close={close} gone={c.id === at ? () => go("") : undefined} />}</Pop></li>
    );
  };
  const pinned = found.filter((c) => c.pinned), rest = found.filter((c) => !c.pinned);
  return (
    <nav className={`side ${open ? "open" : ""}`} aria-label="Menu utama">
      <div className="brand"><Mark /><b>{brand.name}</b><button type="button" className="icon" aria-label="Sembunyikan menu" title="Sembunyikan menu" onClick={onHide}><PanelLeft size={20} /></button></div>
      <button type="button" className="new" onClick={() => go("")}><SquarePen size={18} />Obrolan baru</button>
      <button type="button" className="nav" aria-current={at.startsWith("proyek") ? "page" : undefined} onClick={() => go("proyek")}><Folder size={19} />Proyek</button>
      <button type="button" className="nav" aria-current={at === "artifacts" || at === "lihat" ? "page" : undefined} onClick={() => go("artifacts")}><Shapes size={19} />Artifacts</button>
      <div className="find"><Search size={17} /><input id="search-chats" type="search" placeholder="Cari obrolan" aria-label="Cari obrolan" value={q} onInput={(e) => setQ(e.currentTarget.value)} />{q && <button type="button" aria-label="Kosongkan pencarian" onClick={() => setQ("")}><X size={16} /></button>}</div>
      <div className="chats">
        {pinned.length > 0 && <><h2>Disematkan</h2><ul>{pinned.map(row)}</ul></>}
        {rest.length > 0 && <><h2>Terbaru</h2><ul>{rest.map(row)}</ul></>}
        {!found.length && (q ? <p>Nggak ketemu. Coba kata lain.</p> : <div className="nothing"><Mascot is="empty" size={84} /><p>Belum ada obrolan.</p></div>)}
      </div>
      {engine.prototype && <button type="button" className="nav foot" aria-current={at === "peta" ? "page" : undefined} onClick={() => go("peta")}><MapIcon size={19} />Peta fitur</button>}
    </nav>
  );
}
