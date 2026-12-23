import { useEffect, useRef, useState } from "preact/hooks";
import { Check, ChevronDown, Code, Copy, Ellipsis, Maximize2, MessageSquare, Minimize2, MousePointerClick, PencilLine, RotateCcw, Share2, Table2, X } from "lucide-preact";
import type { Artifact, Engine, Pointed } from "../engine/types";
import { Missing, Pop, ago } from "./bits";
import { Frame, type FrameHandle } from "./Frame";

type Side = "page" | "code" | "sources";

export function ArtifactPanel({ a, engine, version, onVersion, onClose, onPoint, wide, onWide, chatLink }: {
  a: Artifact; engine: Engine; version?: number; onVersion(n?: number): void; onClose(): void;
  onPoint?(p: Pointed): void; wide: boolean; onWide?(): void; chatLink?(): void;
}) {
  const newest = a.versions.at(-1)!, v = a.versions.find((x) => x.n === version) ?? newest, old = v !== newest;
  const [path, setPath] = useState(v.pages[0]!.path);
  const [mode, setMode] = useState<"view" | "edit" | "point">("view");
  const [side, setSide] = useState<Side>("page");
  const [dirty, setDirty] = useState(false), [copied, setCopied] = useState(false);
  const frame = useRef<FrameHandle | null>(null);
  const page = v.pages.find((p) => p.path === path) ?? v.pages[0]!;
  useEffect(() => { setMode("view"); setSide("page"); setDirty(false); }, [a.id, v.n]);
  const leave = () => { setMode("view"); setDirty(false); };

  return (
    <section className="panel" aria-label={`Artifact ${a.name}`}>
      <header>
        <button type="button" className="icon" aria-label="Tutup artifact" title="Tutup" onClick={onClose}><X size={21} /></button>
        <Pop label="Pilih versi" className="title" button={<><b>{a.name}</b><small>Versi {v.n}{old ? "" : `, ${ago(v.at)}`} <ChevronDown size={14} /></small></>}>
          {(close) => (<>
            <p className="menu-head">Versi <Missing /></p>
            {[...a.versions].reverse().map((x) => <button key={x.n} type="button" className="row" aria-pressed={x === v} onClick={() => { onVersion(x === newest ? undefined : x.n); close(); }}><span><b>Versi {x.n}: {x.note}</b><small>{x.by === "agent" ? "Dibuat agent" : "Kamu"}, {ago(x.at)}</small></span>{x === v && <Check size={18} />}</button>)}
          </>)}
        </Pop>
        <span className="grow" />
        <Pop label="Bagikan" className="icon" align="right" button={<Share2 size={19} />}>{() => <ShareBox a={a} engine={engine} />}</Pop>
        <Pop label="Lainnya" className="icon" align="right" button={<Ellipsis size={21} />}>
          {(close) => (<>
            <button type="button" className="row" onClick={() => { leave(); setSide(side === "code" ? "page" : "code"); close(); }}><Code size={18} /><span><b>{side === "code" ? "Lihat halamannya" : "Lihat kodenya"}</b></span></button>
            <button type="button" className="row" onClick={() => { navigator.clipboard.writeText(page.html).then(() => setCopied(true)).catch(() => {}); }}><Copy size={18} /><span><b>{copied ? "Tersalin" : "Salin kodenya"}</b></span></button>
            {chatLink && <button type="button" className="row" onClick={() => { close(); chatLink(); }}><MessageSquare size={18} /><span><b>Buka obrolannya</b></span></button>}
          </>)}
        </Pop>
        {onWide && <button type="button" className="icon wideonly" aria-label={wide ? "Kecilkan" : "Lebarkan"} title={wide ? "Kecilkan" : "Lebarkan"} onClick={onWide}>{wide ? <Minimize2 size={19} /> : <Maximize2 size={19} />}</button>}
      </header>

      <div className="bar">
        {mode === "edit" ? (<>
          <p>Ketuk tulisan yang mau diganti</p><span className="grow" />
          <button type="button" className="chip" onClick={leave}>Batal</button>
          <button type="button" className="chip solid" disabled={!dirty} onClick={() => frame.current?.read()}>Simpan</button>
        </>) : old ? (<>
          <p>Ini versi lama</p><span className="grow" />
          <button type="button" className="chip" onClick={() => onVersion(undefined)}>Ke terbaru</button>
          <button type="button" className="chip solid" onClick={() => { engine.restore(a.id, v.n); onVersion(undefined); }}><RotateCcw size={15} />Pakai versi ini</button>
        </>) : (<>
          {(v.pages.length > 1 || a.sources) && <div className="tabs">{v.pages.map((p) => <button key={p.path} type="button" aria-pressed={side === "page" && p === page} onClick={() => { setSide("page"); setPath(p.path); }}>{p.title}</button>)}
            {a.sources && <button type="button" aria-pressed={side === "sources"} onClick={() => { leave(); setSide("sources"); }}><Table2 size={15} />Sumber</button>}</div>}
          <span className="grow" />
          {onPoint && <button type="button" className="chip" aria-pressed={mode === "point"} onClick={() => { setSide("page"); setMode(mode === "point" ? "view" : "point"); }}><MousePointerClick size={16} />Tunjuk</button>}
          <button type="button" className="chip" onClick={() => { setSide("page"); setMode("edit"); }}><PencilLine size={16} />Ubah</button>
        </>)}
      </div>
      {mode === "point" && <p className="hint">Ketuk bagian yang mau kamu minta diubah.</p>}

      {side === "code" ? <pre className="code">{page.html}</pre>
        : side === "sources" && a.sources ? (
          <div className="sources"><h3>Dari mana angkanya</h3><p>{a.sources.file}, {a.sources.rows} baris</p>
            <dl>{a.sources.figures.map((f) => <div key={f.name}><dt>{f.name}</dt><dd><b>{f.result}</b><pre>{f.how}</pre></dd></div>)}</dl></div>
        ) : (
          <Frame key={`${a.id}/${v.n}/${page.path}/${mode === "edit"}`} html={page.html} title={`${a.name}: ${page.title}`} mode={mode} handle={frame}
            onGo={(p) => { if (v.pages.some((x) => x.path === p)) setPath(p); }}
            onPoint={(l) => { setMode("view"); onPoint?.({ label: l }); }} onDirty={() => setDirty(true)}
            onHtml={(html) => { engine.saveEdit(a.id, page.path, html); leave(); }} />
        )}
    </section>
  );
}

export function ShareBox({ a, engine }: { a: Artifact; engine: Engine }) {
  const [days, setDays] = useState(7), [pass, setPass] = useState<string | null>(null), [copied, setCopied] = useState(false), url = a.share?.url;
  if (a.share) return <div className="tell"><b>Tautannya aktif</b><p>Sampai {new Date(a.share.until).toLocaleDateString("id-ID", { day: "numeric", month: "long" })}{a.share.password ? ", pakai kata sandi" : ""}.{engine.prototype && " Ini contoh, jadi belum ada alamat aslinya."}</p>{url && <button type="button" className="chip solid" onClick={() => navigator.clipboard.writeText(url).then(() => setCopied(true)).catch(engine.remote?.notice)}><Copy size={15} />{copied ? "Tersalin" : "Salin tautan"}</button>}<button type="button" className="chip" onClick={() => engine.unshare(a.id)}>Cabut tautan</button></div>;
  return (
    <div className="tell">
      <b>Bagikan lewat tautan</b><p>Yang buka cuma bisa lihat, tanpa akun.</p>
      <div className="seg">{[1, 7, 14].map((d) => <button key={d} type="button" aria-pressed={d === days} onClick={() => setDays(d)}>{d} hari</button>)}</div>
      <label className="tick"><input id="share-password-toggle" type="checkbox" checked={pass !== null} onChange={(e) => setPass(e.currentTarget.checked ? "" : null)} />Pakai kata sandi</label>
      {pass !== null && <input id="share-password" type="text" autoComplete="off" placeholder="Minimal 8 huruf" aria-label="Kata sandi tautan" value={pass} onInput={(e) => setPass(e.currentTarget.value)} />}
      <button type="button" className="chip solid" disabled={pass !== null && pass.length < 8} onClick={() => engine.share(a.id, days, pass ?? "")}>{engine.prototype ? "Bikin tautan contoh" : "Bikin tautan"}</button>
    </div>
  );
}
