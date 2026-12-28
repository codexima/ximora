/**
 * The artifact panel for the real engine. The page is framed from the address Nouride gives, not assembled here: view
 * mode runs the page's scripts, edit mode only runs Nouride's script, which adds the Ask and Edit words buttons to each
 * part. Every message from the frame carries a random channel made for a single load.
 */
import { useCallback, useEffect, useRef, useState } from "preact/hooks";
import { Ellipsis, Maximize2, Minimize2, PencilLine, RotateCw, Share2, Table2, X } from "lucide-preact";
import type { Artifact, Edit, Engine, Pointed, RemotePlace } from "../engine/types";
import { ShareBox } from "./ArtifactPanel";
import { t, tell } from "../words";
import { Markdown, Pop, kindOf } from "./bits";

const channelId = () => Array.from(crypto.getRandomValues(new Uint8Array(24)), (b) => "abcdefghijklmnopqrstuvwxyz0123456789"[b % 36]).join("");
const folderOf = (p: string) => p.slice(0, p.lastIndexOf("/") + 1);
const isPage = (v: unknown): v is string => typeof v === "string" && v.length > 0 && v.length < 300 && !v.startsWith("/") && !v.split("/").includes("..");
const label = (p: string) => p.slice(p.lastIndexOf("/") + 1).replace(/\.\w+$/, "").replace(/^index$/, t("Main")).replace(/[-_]/g, " ");
const cut = (v: unknown, n: number) => String(v ?? "").slice(0, n);

/** What the agent is told about the part pointed at: its label, its marker in the file, its first words, and where it is. */
export function askOf(page: string, d: Record<string, unknown>): Pointed {
  const words = cut(d.words, 80), name = cut(d.label, 80), tag = cut(d.tag, 40), inside = cut(d.within, 80);
  const id = typeof d.id === "string" ? ` (data-mid ${d.id})` : "", around = [inside && `"${inside}"`, typeof d.withinId === "string" && `(data-mid ${d.withinId})`].filter(Boolean).join(" ");
  return { label: name || words || tag, detail: `On the page ${page}:\n1. ${name ? `${name} (${tag})` : tag}${words ? ` "${words}"` : ""}${id}${around ? ` in ${around}` : ""}` };
}

function Table({ text, sep }: { text: string; sep: string }) {
  const rows = parseTable(text, sep).slice(0, 500);
  return <div className="sheet"><table><thead><tr>{rows[0]?.map((c, i) => <th key={i}>{c}</th>)}</tr></thead><tbody>{rows.slice(1).map((r, i) => <tr key={i}>{r.map((c, j) => <td key={j}>{c}</td>)}</tr>)}</tbody></table></div>;
}
export function parseTable(text: string, sep: string): string[][] {
  const rows: string[][] = [[""]];
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i]!, row = rows.at(-1)!;
    if (quoted) { if (c === '"' && text[i + 1] === '"') { row[row.length - 1] += '"'; i++; } else if (c === '"') quoted = false; else row[row.length - 1] += c; }
    else if (c === '"') quoted = true; else if (c === sep) row.push(""); else if (c === "\n") rows.push([""]); else if (c !== "\r") row[row.length - 1] += c;
  }
  return rows.filter((r) => r.length > 1 || r[0]);
}

export function RemotePanel({ a, place, engine, wide, onWide, onClose, onPoint }: { a: Artifact; place: RemotePlace; engine: Engine; wide: boolean; onWide(): void; onClose(): void; onPoint?(p: Pointed): void }) {
  const api = engine.remote!, { agent } = place;
  const [path, setPath] = useState(place.path), [editing, setEditing] = useState(false), [side, setSide] = useState<"page" | "sources">("page");
  const [load, setLoad] = useState<{ src: string; channel: string; path: string } | null>(null), [again, setAgain] = useState(0);
  const [pending, setPending] = useState<Map<string, Edit>>(new Map()), [text, setText] = useState<{ was: string; now: string; sha: string; masked: boolean } | null>(null);
  const [sources, setSources] = useState<Awaited<ReturnType<typeof api.sources>> | null>(null), [changed, setChanged] = useState(false), [saving, setSaving] = useState(false);
  const frame = useRef<HTMLIFrameElement>(null), sha = useRef<string | null>(null);
  const kind = place.pages.find((p) => p.path === path)?.kind ?? "html", words = kind === "markdown" || kind === "table";
  const dirty = pending.size > 0 || (text !== null && text.now !== text.was);

  /** Opens a page for viewing. */
  useEffect(() => {
    if (editing && !words) return;
    let on = true;
    setPending(new Map()); setChanged(false);
    void (async () => {
      try {
        if (words) { const t = await api.text(agent, path); if (on) { sha.current = t.sha256; setText({ was: t.text, now: t.text, sha: t.sha256, masked: t.masked }); } return; }
        setText(null);
        const channel = channelId(), [src, about] = await Promise.all([api.view(agent, path, channel), api.about(agent, path)]);
        if (on) { sha.current = about.sha256; setLoad({ src, channel, path }); }
      } catch (e) { if (on) api.notice(e); }
    })();
    return () => { on = false; };
  }, [agent, path, editing, words, again]);
  useEffect(() => { api.sources(agent, place.path).then((s) => setSources(s.calculations.length || s.files.length ? s : null)).catch(() => setSources(null)); }, [agent, place.path, again]);

  /** The agent may change the file at any time: checked every three seconds, and reloaded unless you are editing. */
  useEffect(() => {
    const t = setInterval(() => {
      if (document.visibilityState !== "visible" || saving) return;
      api.about(agent, path).then((x) => { if (!sha.current || x.sha256 === sha.current) return; if (editing || dirty) setChanged(true); else { sha.current = x.sha256; setAgain((n) => n + 1); } }).catch(() => {});
    }, 3000);
    return () => clearInterval(t);
  }, [agent, path, editing, dirty, saving]);

  const heard = useRef<(d: Record<string, unknown>) => void>(() => {});
  heard.current = (d) => {
    if (d.kind === "shown" && isPage(d.page) && !editing) {
      const next = folderOf(place.path) + d.page;
      // A link inside the page moves its own frame: the tab follows, and the frame must not load twice.
      if (next !== path && load) { setLoad({ ...load, path: next }); shownAt.current = next; }
    } else if (d.kind === "edit" && typeof d.id === "string" && Array.isArray(d.before) && Array.isArray(d.after)) {
      const e = d as unknown as Edit;
      setPending((was) => { const next = new Map(was); if (JSON.stringify(e.before) === JSON.stringify(e.after)) next.delete(e.id); else next.set(e.id, { id: e.id, before: e.before, after: e.after }); return next; });
    } else if (d.kind === "ask" && editing) { setEditing(false); onPoint?.(askOf(load?.path ?? path, d)); }
    else if (d.kind === "broken") api.notice(tell("Only the words can be changed. Undo that last change."));
  };
  const shownAt = useRef(path);
  useEffect(() => { shownAt.current = path; }, [path, again]);
  useEffect(() => {
    if (!load) return;
    const hear = (e: MessageEvent) => { const d = e.data as Record<string, unknown> | null; if (e.source === frame.current?.contentWindow && d && d.nrArtifact === load.channel) heard.current(d); };
    window.addEventListener("message", hear);
    return () => window.removeEventListener("message", hear);
  }, [load?.channel]);

  /** What is on screen now, so edit mode shows the same even though its scripts are stopped. */
  const snapshot = useCallback(() => new Promise<string | undefined>((done) => {
    const w = frame.current?.contentWindow;
    if (!w || !load) return done(undefined);
    const end = (v?: string) => { clearTimeout(t); window.removeEventListener("message", hear); done(v); };
    const hear = (e: MessageEvent) => { const d = e.data as Record<string, unknown> | null; if (e.source === w && d?.nrArtifact === load.channel && d.kind === "snapshot") end(typeof d.html === "string" ? d.html : undefined); };
    const t = setTimeout(() => end(), 700);
    window.addEventListener("message", hear);
    w.postMessage({ nrArtifact: load.channel, kind: "snapshot?" }, "*");
  }), [load]);

  const begin = async () => {
    setSide("page");
    if (words) return setEditing(true);
    const on = shownAt.current;
    try {
      await api.ids(agent, on);
      const shown = await snapshot(), channel = channelId();
      const [src, about] = await Promise.all([api.editView(agent, on, channel, shown), api.about(agent, on)]);
      sha.current = about.sha256;
      setPath(on); setEditing(true); setPending(new Map()); setLoad({ src, channel, path: on });
      if (!onPoint) setTimeout(() => frame.current?.contentWindow?.postMessage({ nrArtifact: channel, kind: "no-ask" }, "*"), 600);
    } catch (e) { api.notice(e); }
  };
  const save = async () => {
    setSaving(true);
    try {
      sha.current = words && text ? await api.saveText(agent, path, text.now, text.sha) : await api.edit(agent, path, [...pending.values()]);
      setPending(new Map()); setText(null); setEditing(false); setAgain((n) => n + 1);
    } catch (e) { api.notice(e); }
    setSaving(false);
  };
  const cancel = () => { setPending(new Map()); setEditing(false); setAgain((n) => n + 1); };
  const at = load && !words ? load.path : path;

  return (
    <section className="panel" aria-label={t("Artifact {name}", { name: a.name })}>
      <header>
        <button type="button" className="icon" aria-label={t("Close artifact")} title={t("Close")} onClick={onClose}><X size={21} /></button>
        <div className="title"><b>{a.name}</b><small>{kindOf(a)}</small></div>
        <span className="grow" />
        <Pop label={t("Share")} className="icon" align="right" button={<Share2 size={19} />}>{() => <RemoteShare a={a} place={place} engine={engine} />}</Pop>
        <Pop label={t("More")} className="icon" align="right" button={<Ellipsis size={21} />}>{(close) => <button type="button" className="row" onClick={() => { close(); cancel(); }}><RotateCw size={18} /><span><b>{t("Reload")}</b></span></button>}</Pop>
        <button type="button" className="icon wideonly" aria-label={wide ? t("Shrink") : t("Widen")} title={wide ? t("Shrink") : t("Widen")} onClick={onWide}>{wide ? <Minimize2 size={19} /> : <Maximize2 size={19} />}</button>
      </header>
      <div className="bar">
        {editing ? (<>
          <p>{words ? t("Change the text") : onPoint ? t("Tap a part. Ask to have it changed, Edit words to change it yourself.") : t("Tap a part, then Edit words.")}</p><span className="grow" />
          <button type="button" className="chip" onClick={cancel}>{t("Cancel")}</button><button type="button" className="chip solid" disabled={!dirty || saving} onClick={() => void save()}>{t("Save")}</button>
        </>) : (<>
          {(place.pages.length > 1 || sources) && <div className="tabs">{place.pages.map((p) => <button key={p.path} type="button" aria-pressed={side === "page" && p.path === at} onClick={() => { setSide("page"); if (p.path !== path) setPath(p.path); else if (p.path !== at) setAgain((n) => n + 1); }}>{label(p.path)}</button>)}
            {sources && <button type="button" aria-pressed={side === "sources"} onClick={() => setSide("sources")}><Table2 size={15} />{t("Sources")}</button>}</div>}
          <span className="grow" />
          {(kind === "html" || (kind === "markdown" && !text?.masked)) && <button type="button" className="chip" onClick={() => void begin()}><PencilLine size={16} />{t("Edit")}</button>}
        </>)}
      </div>
      {changed && <p className="hint">{t("The agent just changed this page. Saving may be refused; cancel to see the newest.")}</p>}
      {side === "sources" && sources ? <div className="sources"><h3>{t("Where the numbers come from")}</h3>{sources.files.map((f) => <p key={f.path}>{t("{file}, {n} rows", { file: f.path, n: f.rows })}</p>)}<dl>{sources.calculations.map((c) => <div key={c.name}><dt>{c.name}</dt><dd><b>{c.result}</b><pre>{c.how}</pre></dd></div>)}</dl></div>
        : words ? (text ? (editing ? <textarea className="code" id="edit-page" aria-label={t("Page content")} value={text.now} onInput={(e) => setText({ ...text, now: e.currentTarget.value })} /> : kind === "table" ? <Table text={text.now} sep={path.endsWith(".tsv") ? "\t" : ","} /> : <div className="paper"><Markdown text={text.now} /></div>) : <p className="empty wait">{t("Opening…")}</p>)
        : load ? <iframe key={load.channel} ref={frame} className="frame" title={a.name} src={load.src} {...(kind === "pdf" ? {} : { sandbox: "allow-scripts allow-downloads" })} />
        : <p className="empty wait">{t("Opening…")}</p>}
    </section>
  );
}

/** Links that are still alive are read from Nouride each time the box opens. */
function RemoteShare({ a, place, engine }: { a: Artifact; place: RemotePlace; engine: Engine }) {
  const [state, setState] = useState<{ publicUrl: string | null; live?: Artifact["share"] } | null>(null);
  useEffect(() => { engine.remote!.shares(place.agent, place.path).then((s) => { const l = s.links[0]; setState({ publicUrl: s.publicUrl, live: l && { id: l.id, url: l.url, until: l.expiresAt, password: l.password } }); }).catch(engine.remote!.notice); }, [a.share]);
  if (!state) return <div className="tell"><p>{t("Checking…")}</p></div>;
  if (!state.publicUrl) return <div className="tell"><b>{t("Can't be shared yet")}</b><p>{t("This Nouride has no public address yet, so nobody else could open the link.")}</p></div>;
  return <ShareBox a={{ ...a, share: a.share ?? state.live }} engine={{ ...engine, unshare: () => { const id = (a.share ?? state.live)?.id; if (id) engine.revoke?.(a.id, id); setState({ ...state, live: undefined }); } }} />;
}
