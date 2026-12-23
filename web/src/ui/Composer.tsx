import { useEffect, useRef, useState } from "preact/hooks";
import { ArrowUp, Check, ChevronDown, File as FileIcon, Folder, Mic, MousePointerClick, Plus, Square, X } from "lucide-preact";
import { effortName, modelName, type FileRef, type Option, type Pointed, type Project } from "../engine/types";
import { Missing, Pop, go, size, useKept } from "./bits";

const COMMANDS = [["/new", "Mulai obrolan baru"], ["/btw", "Tanya sampingan tanpa ganggu kerjaan"], ["/model", "Ganti model obrolan ini"], ["/stop", "Hentikan yang lagi jalan"]] as const;

export interface Outgoing { text: string; files: FileRef[] }

export function ModelPicker({ model, effort, models, efforts, onPick }: { model: string; effort: string; models: Option[]; efforts: Option[]; onPick(model: string, effort: string): void }) {
  return (
    <Pop label="Ganti model" className="chip quiet" align="right" up button={<><span>{modelName(model)}</span><small>{effort && effortName(effort)}</small><ChevronDown size={15} /></>}>
      {(close) => (
        <>
          {!models.length && <p className="menu-head">Daftar modelnya belum kebaca. Ketik /model lalu namanya di obrolan.</p>}
          {models.map((m) => (
            <button key={m.id} type="button" className="row" aria-pressed={m.id === model} onClick={() => { onPick(m.id, effort); close(); }}>
              <span><b>{m.name}</b>{m.note && <small>{m.note}</small>}</span>{m.id === model && <Check size={18} />}
            </button>
          ))}
          <p className="menu-head">Seberapa dalam mikirnya</p>
          <div className="seg">{efforts.map((e) => <button key={e.id} type="button" aria-pressed={e.id === effort} onClick={() => onPick(model, e.id)}>{e.name}</button>)}</div>
        </>
      )}
    </Pop>
  );
}

export function Composer({ id, placeholder, busy, pointed, onUnpoint, onSend, onStop, model, effort, models, efforts, onModel, prototype, project, projects, onProject, focusOn }: {
  id: string; placeholder: string; busy?: boolean; pointed?: Pointed; onUnpoint?(): void;
  onSend(o: Outgoing): void; onStop?(): void;
  model: string; effort: string; models: Option[]; efforts: Option[]; prototype: boolean; onModel(model: string, effort: string): void;
  project?: Project; projects?: Project[]; onProject?(id: string | null): void; focusOn?: unknown;
}) {
  const [text, setText] = useKept(`paimon-draft-${id}`, "");
  const [files, setFiles] = useState<FileRef[]>([]);
  const area = useRef<HTMLTextAreaElement>(null), pick = useRef<HTMLInputElement>(null);
  useEffect(() => { const a = area.current; if (a) { a.style.height = "auto"; a.style.height = `${Math.min(a.scrollHeight, 220)}px`; } }, [text]);
  useEffect(() => { if (focusOn) area.current?.focus(); }, [focusOn]);

  const ready = text.trim().length > 0 || files.length > 0;
  const send = () => {
    if (!ready) return;
    const t = text.trim();
    if (t === "/new") { setText(""); return go(""); }
    if (t === "/stop") { setText(""); return onStop?.(); }
    onSend({ text: t, files });
    setText(""); setFiles([]);
  };
  const slash = /^\/\S*$/.test(text) ? COMMANDS.filter(([c]) => c.startsWith(text)) : [];

  return (
    <div className="composer" onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); take(e.dataTransfer?.files ?? null); }}>
      {slash.length > 0 && <div className="slash">{slash.map(([c, d]) => <button key={c} type="button" className="row" onClick={() => { setText(c === "/btw" ? "/btw " : c); area.current?.focus(); }}><span><b>{c}</b><small>{d}</small></span></button>)}</div>}
      {(files.length > 0 || pointed) && (
        <div className="chips">
          {pointed && <span className="chip on"><MousePointerClick size={15} />{pointed.label}<button type="button" aria-label="Lepas bagian yang ditunjuk" onClick={onUnpoint}><X size={15} /></button></span>}
          {files.map((f) => <span className="chip" key={f.name}><FileIcon size={15} />{f.name}<small>{size(f.bytes)}</small><button type="button" aria-label={`Lepas ${f.name}`} onClick={() => setFiles(files.filter((x) => x !== f))}><X size={15} /></button></span>)}
        </div>
      )}
      <textarea id={`tulis-${id}`} ref={area} rows={1} value={text} aria-label={placeholder} placeholder={placeholder} onInput={(e) => setText(e.currentTarget.value)}
        onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing && !matchMedia("(pointer: coarse)").matches) { e.preventDefault(); send(); } }} />
      <div className="tools">
        <input ref={pick} type="file" multiple hidden onChange={(e) => { take(e.currentTarget.files); e.currentTarget.value = ""; }} />
        <button type="button" className="icon" aria-label="Lampirkan file" title="Lampirkan file" onClick={() => pick.current?.click()}><Plus size={21} /></button>
        {onProject && (
          <Pop label="Pilih proyek" up className="chip quiet" button={<><Folder size={16} /><span>{project?.name ?? "Tanpa proyek"}</span></>}>
            {(close) => [null, ...(projects ?? [])].map((p) => (
              <button key={p?.id ?? "-"} type="button" className="row" aria-pressed={p?.id === project?.id} onClick={() => { onProject(p?.id ?? null); close(); }}><span><b>{p?.name ?? "Tanpa proyek"}</b><small>{p?.about ?? "Dijawab agent utama"}</small></span></button>
            ))}
          </Pop>
        )}
        <span className="grow" />
        <ModelPicker models={models} efforts={efforts} model={model} effort={effort} onPick={onModel} />
        {prototype && <Pop label="Input suara" className="icon" align="right" up button={<Mic size={20} />}>
          {() => <div className="tell"><Missing>Perlu dibikin</Missing><p>Nouride sudah bisa nerima rekaman dan nyalin jadi teks kalau layanan transkripnya diisi. Yang belum ada cuma tombol rekam ini.</p></div>}
        </Pop>}
        {busy && !ready
          ? <button type="button" className="send" aria-label="Hentikan" title="Hentikan" onClick={onStop}><Square size={15} fill="currentColor" /></button>
          : <button type="button" className="send" aria-label="Kirim" title="Kirim" disabled={!ready} onClick={send}><ArrowUp size={21} /></button>}
      </div>
    </div>
  );
  function take(list: FileList | null) {
    if (list?.length) setFiles((was) => [...was, ...[...list].filter((f) => !was.some((w) => w.name === f.name)).map((f) => ({ name: f.name, bytes: f.size, file: f }))]);
  }
}
