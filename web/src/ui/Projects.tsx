import { useEffect, useRef, useState } from "preact/hooks";
import { FileText, FileUp, Plus, Trash2 } from "lucide-preact";
import { type Artifact, type Engine, type Project } from "../engine/types";
import { Mascot, Missing, Tile, focus, ago, go, size } from "./bits";
import { Composer } from "./Composer";
import { Thumb } from "./Frame";

export const openArtifact = (a: Artifact) => go(a.chatId ?? "lihat", a.id);

export function Gallery({ list, projects }: { list: Artifact[]; projects?: Project[] }) {
  return (
    <div className="gallery">{list.map((a) => (
      <button key={a.id} type="button" onClick={() => openArtifact(a)}>
        <Thumb a={a} html={a.versions.at(-1)?.pages[0]!.html} /><b>{a.name}</b><small>{projects ? projects.find((p) => p.id === a.projectId)?.name ?? "Tanpa proyek" : a.kind}{a.updatedAt !== undefined && `, ${ago(a.updatedAt)}`}</small>
      </button>
    ))}</div>
  );
}

export function ArtifactsPage({ engine }: { engine: Engine }) {
  const { artifacts, projects } = engine.get();
  const [q, setQ] = useState("");
  useEffect(() => engine.openGallery(), []);
  const list = artifacts.filter((a) => `${a.name} ${a.kind} ${projects.find((p) => p.id === a.projectId)?.name ?? ""}`.toLowerCase().includes(q.toLowerCase())).sort((a, b) => (b.updatedAt ?? 0) - (a.updatedAt ?? 0));
  return (
    <div className="page"><div className="head"><h1>Artifacts</h1><input id="search-artifacts" type="search" placeholder="Cari artifact" aria-label="Cari artifact" value={q} onInput={(e) => setQ(e.currentTarget.value)} /></div>
      {list.length ? <Gallery list={list} projects={projects} /> : q ? <p className="empty">Nggak ada artifact yang cocok dengan “{q}”.</p> : <div className="nothing"><Mascot is="empty" size={120} /><p>Belum ada artifact. Minta agent bikin sesuatu di obrolan, nanti kumpul di sini.</p></div>}</div>
  );
}

export function ProjectsPage({ engine }: { engine: Engine }) {
  const { projects, chats } = engine.get();
  const [making, setMaking] = useState(false);
  return (
    <div className="page"><div className="head"><h1>Proyek</h1>{!making && <button type="button" className="chip solid" onClick={() => setMaking(true)}><Plus size={17} />Proyek baru</button>}</div>
      {making && <ProjectForm engine={engine} onDone={(id) => { setMaking(false); if (id) go(`proyek-${id}`); }} />}
      {!projects.length && !making && <div className="nothing"><Mascot is="empty" size={120} /><p>Belum ada proyek. Satu proyek menampung obrolan, file, dan instruksinya sendiri.</p></div>}
      <div className="projects">{[...projects].sort((a, b) => b.updatedAt - a.updatedAt).map((p) => (
        <button key={p.id} type="button" onClick={() => go(`proyek-${p.id}`)}><Tile seed={p.id} /><span><b>{p.name}</b><span>{p.about}</span><small>{chats.filter((c) => c.projectId === p.id).length} obrolan, {p.files.length} file</small></span></button>
      ))}</div></div>
  );
}

function ProjectForm({ engine, onDone }: { engine: Engine; onDone(id?: string): void }) {
  const [name, setName] = useState(""), [about, setAbout] = useState(""), [instructions, setIns] = useState(""), [picked, setModel] = useState<string>(), [exec, setExec] = useState(false), [busy, setBusy] = useState(false);
  const { models, main } = engine.get(), list = models[""] ?? [], model = picked ?? main.model;
  return (
    <form className="form" onSubmit={(e) => { e.preventDefault(); if (!name.trim() || busy) return; setBusy(true); void engine.createProject({ name: name.trim(), about: about.trim(), instructions, model, exec }).then((id) => { setBusy(false); if (id) onDone(id); }); }}>
      <label htmlFor="project-name">Nama proyek</label><input id="project-name" ref={focus} required maxLength={60} value={name} onInput={(e) => setName(e.currentTarget.value)} />
      <label htmlFor="project-about">Buat apa</label><input id="project-about" maxLength={150} value={about} onInput={(e) => setAbout(e.currentTarget.value)} />
      <label htmlFor="project-instructions">Instruksi</label><textarea id="project-instructions" rows={4} placeholder="Gaya bahasa, aturan, dan hal yang harus selalu diingat" value={instructions} onInput={(e) => setIns(e.currentTarget.value)} />
      <label htmlFor="project-model">Model</label><select id="project-model" value={model} onInput={(e) => setModel(e.currentTarget.value)}>{!list.some((m) => m.id === model) && <option value={model}>{model || "Bawaan"}</option>}{list.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}</select>
      <label className="tick" htmlFor="project-commands"><input id="project-commands" type="checkbox" checked={exec} onChange={(e) => setExec(e.currentTarget.checked)} />Boleh jalanin perintah di VPS, tapi tetap minta izin dulu</label>
      <div className="acts"><button type="submit" className="main" disabled={!name.trim() || busy}>{busy ? "Lagi dibikin…" : "Bikin proyek"}</button><button type="button" onClick={() => onDone()}>Batal</button></div>
    </form>
  );
}

function Editable({ id, title, value, empty, onSave, note }: { id: string; title: string; value: string; empty: string; onSave(v: string): void; note?: string }) {
  const [draft, setDraft] = useState<string | null>(null);
  return (
    <section><div className="head"><h2>{title}</h2>{draft === null && <button type="button" className="link" onClick={() => setDraft(value)}>Ubah</button>}</div>
      {draft === null ? <p className={value ? "text" : "text empty"}>{value || empty}</p>
        : <><textarea id={id} aria-label={title} ref={focus} rows={8} value={draft} onInput={(e) => setDraft(e.currentTarget.value)} /><div className="acts"><button type="button" className="main" onClick={() => { onSave(draft); setDraft(null); }}>Simpan</button><button type="button" onClick={() => setDraft(null)}>Batal</button></div></>}
      {note && <p className="fine">{note}</p>}</section>
  );
}

export function ProjectPage({ engine, project: p }: { engine: Engine; project: Project }) {
  const { chats, artifacts, models, efforts } = engine.get();
  useEffect(() => engine.openProject(p.id), [p.id]);
  const mine = chats.filter((c) => c.projectId === p.id).sort((a, b) => b.updatedAt - a.updatedAt), made = artifacts.filter((a) => a.projectId === p.id);
  const [choice, setChoice] = useState<{ model?: string; effort?: string }>({});
  const pick = useRef<HTMLInputElement>(null);
  return (
    <div className="project">
      <div className="cover"><Tile seed={p.id} scale={56} /></div>
      <div className="page"><h1>{p.name}</h1><p className="lead">{p.about}</p>
        <div className="two">
          <div>
            <Composer id={`proyek-${p.id}`} placeholder={`Mulai obrolan di ${p.name}`} models={models[p.id] ?? []} efforts={efforts} prototype={engine.prototype} model={choice.model ?? p.model} effort={choice.effort ?? (engine.prototype ? "medium" : "")} onModel={(m, e) => setChoice({ ...(m !== p.model ? { model: m } : {}), ...(e ? { effort: e } : {}) })} onSend={(o) => void engine.send(null, { ...o, projectId: p.id, ...choice }).then((id) => id && go(id))} />
            <h2>Obrolan</h2>
            {mine.length ? <ul className="list">{mine.map((c) => <li key={c.id}><button type="button" onClick={() => go(c.id)}><b>{c.title}</b><small>{ago(c.updatedAt)}</small></button></li>)}</ul> : <p className="empty">Belum ada obrolan. Tulis di atas buat mulai yang pertama.</p>}
            <h2>Artifacts</h2>
            {made.length ? <Gallery list={made} /> : <p className="empty">Yang dibikin di proyek ini bakal kumpul di sini.</p>}
          </div>
          <aside>
            <Editable id="edit-instructions" title="Instruksi" value={p.instructions} empty="Belum ada. Tulis gaya bahasa dan aturan proyeknya." onSave={(v) => engine.updateProject(p.id, { instructions: v })} />
            <section><div className="head"><h2>File</h2><button type="button" className="link" onClick={() => pick.current?.click()}><FileUp size={16} />Tambah</button></div>
              <input ref={pick} type="file" multiple hidden onChange={(e) => { engine.addFiles(p.id, [...(e.currentTarget.files ?? [])].map((f) => ({ name: f.name, bytes: f.size, file: f }))); e.currentTarget.value = ""; }} />
              {p.files.length ? <ul className="files">{p.files.map((f) => <li key={f.name}><FileText size={18} /><span>{f.name}<small>{size(f.bytes)}{f.status === "indexed" ? "" : ", disimpan tapi isinya nggak dibaca"}</small></span><button type="button" className="icon small" aria-label={`Hapus ${f.name}`} title="Hapus" onClick={() => engine.removeFile(p.id, f.name)}><Trash2 size={16} /></button></li>)}</ul> : <p className="text empty">Belum ada file.</p>}
              <p className="fine">Agent nyari bagian yang cocok, bukan baca semuanya tiap kali.</p></section>
            <Editable id="edit-notes" title="Catatan agent" value={p.notes} empty="Agent bakal nulis sendiri di sini, dalam bahasa Inggris." onSave={(v) => engine.setNotes(p.id, v)} note="Khusus proyek ini." />
            <section><div className="head"><h2>Ingatan obrolan</h2></div><p className="text">Masih nyampur: agent bisa ingat obrolanmu dari proyek lain.</p><p><Missing>Pemisahnya belum ada di Nouride</Missing></p></section>
          </aside>
        </div>
      </div>
    </div>
  );
}
