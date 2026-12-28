import { useEffect, useRef, useState } from "preact/hooks";
import { FileText, FileUp, Plus, Trash2 } from "lucide-preact";
import { type Artifact, type Engine, type Project } from "../engine/types";
import { t } from "../words";
import { Mascot, Missing, Tile, focus, ago, go, kindOf, size, titleOf } from "./bits";
import { Composer } from "./Composer";
import { Thumb } from "./Frame";

export const openArtifact = (a: Artifact) => go(a.chatId ?? "lihat", a.id);

export function Gallery({ list, projects }: { list: Artifact[]; projects?: Project[] }) {
  return (
    <div className="gallery">{list.map((a) => (
      <button key={a.id} type="button" onClick={() => openArtifact(a)}>
        <Thumb a={a} html={a.versions.at(-1)?.pages[0]!.html} /><b>{a.name}</b><small>{projects ? projects.find((p) => p.id === a.projectId)?.name ?? t("No project") : kindOf(a)}{a.updatedAt !== undefined && `, ${ago(a.updatedAt)}`}</small>
      </button>
    ))}</div>
  );
}

export function ArtifactsPage({ engine }: { engine: Engine }) {
  const { artifacts, projects } = engine.get();
  const [q, setQ] = useState("");
  useEffect(() => engine.openGallery(), []);
  // A chat may show a card from an agent that is hidden. The card opens, but the gallery is for what is shown here.
  const list = artifacts.filter((a) => a.projectId === null || projects.some((p) => p.id === a.projectId)).filter((a) => `${a.name} ${kindOf(a)} ${projects.find((p) => p.id === a.projectId)?.name ?? ""}`.toLowerCase().includes(q.toLowerCase())).sort((a, b) => (b.updatedAt ?? 0) - (a.updatedAt ?? 0));
  return (
    <div className="page"><div className="head"><h1>{t("Artifacts")}</h1><input id="search-artifacts" type="search" placeholder={t("Search artifacts")} aria-label={t("Search artifacts")} value={q} onInput={(e) => setQ(e.currentTarget.value)} /></div>
      {list.length ? <Gallery list={list} projects={projects} /> : q ? <p className="empty">{t("No artifact matches “{q}”.", { q })}</p> : <div className="nothing"><Mascot is="empty" size={120} /><p>{t("No artifacts yet. Ask the agent to make something in a chat, and it will show up here.")}</p></div>}</div>
  );
}

export function ProjectsPage({ engine }: { engine: Engine }) {
  const { projects, chats } = engine.get();
  const [making, setMaking] = useState(false);
  return (
    <div className="page"><div className="head"><h1>{t("Projects")}</h1>{!making && <button type="button" className="chip solid" onClick={() => setMaking(true)}><Plus size={17} />{t("New project")}</button>}</div>
      {making && <ProjectForm engine={engine} onDone={(id) => { setMaking(false); if (id) go(`proyek-${id}`); }} />}
      {!projects.length && !making && <div className="nothing"><Mascot is="empty" size={120} /><p>{t("No projects yet. A project holds its own chats, files and instructions.")}</p></div>}
      <div className="projects">{[...projects].sort((a, b) => b.updatedAt - a.updatedAt).map((p) => (
        <button key={p.id} type="button" onClick={() => go(`proyek-${p.id}`)}><Tile seed={p.id} /><span><b>{p.name}</b><span>{p.about}</span><small>{t("{n} chats", { n: chats.filter((c) => c.projectId === p.id).length })}, {t("{n} files", { n: p.files.length })}</small></span></button>
      ))}</div></div>
  );
}

function ProjectForm({ engine, onDone }: { engine: Engine; onDone(id?: string): void }) {
  const [name, setName] = useState(""), [about, setAbout] = useState(""), [instructions, setIns] = useState(""), [picked, setModel] = useState<string>(), [exec, setExec] = useState(false), [busy, setBusy] = useState(false);
  const { models, main } = engine.get(), list = models[""] ?? [], model = picked ?? main.model;
  return (
    <form className="form" onSubmit={(e) => { e.preventDefault(); if (!name.trim() || busy) return; setBusy(true); void engine.createProject({ name: name.trim(), about: about.trim(), instructions, model, exec }).then((id) => { setBusy(false); if (id) onDone(id); }); }}>
      <label htmlFor="project-name">{t("Project name")}</label><input id="project-name" ref={focus} required maxLength={60} value={name} onInput={(e) => setName(e.currentTarget.value)} />
      <label htmlFor="project-about">{t("What for")}</label><input id="project-about" maxLength={150} value={about} onInput={(e) => setAbout(e.currentTarget.value)} />
      <label htmlFor="project-instructions">{t("Instructions")}</label><textarea id="project-instructions" rows={4} placeholder={t("Tone, rules, and things to always remember")} value={instructions} onInput={(e) => setIns(e.currentTarget.value)} />
      <label htmlFor="project-model">{t("Model")}</label><select id="project-model" value={model} onInput={(e) => setModel(e.currentTarget.value)}>{!list.some((m) => m.id === model) && <option value={model}>{model || t("Default")}</option>}{list.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}</select>
      <label className="tick" htmlFor="project-commands"><input id="project-commands" type="checkbox" checked={exec} onChange={(e) => setExec(e.currentTarget.checked)} />{t("May run commands on the VPS, but still asks first")}</label>
      <div className="acts"><button type="submit" className="main" disabled={!name.trim() || busy}>{busy ? t("Creating…") : t("Create project")}</button><button type="button" onClick={() => onDone()}>{t("Cancel")}</button></div>
    </form>
  );
}

function Editable({ id, title, value, empty, onSave, note }: { id: string; title: string; value: string; empty: string; onSave(v: string): void; note?: string }) {
  const [draft, setDraft] = useState<string | null>(null);
  return (
    <section><div className="head"><h2>{title}</h2>{draft === null && <button type="button" className="link" onClick={() => setDraft(value)}>{t("Edit")}</button>}</div>
      {draft === null ? <p className={value ? "text" : "text empty"}>{value || empty}</p>
        : <><textarea id={id} aria-label={title} ref={focus} rows={8} value={draft} onInput={(e) => setDraft(e.currentTarget.value)} /><div className="acts"><button type="button" className="main" onClick={() => { onSave(draft); setDraft(null); }}>{t("Save")}</button><button type="button" onClick={() => setDraft(null)}>{t("Cancel")}</button></div></>}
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
            <Composer id={`proyek-${p.id}`} placeholder={t("Start a chat in {name}", { name: p.name })} models={models[p.id] ?? []} efforts={efforts} prototype={engine.prototype} model={choice.model ?? p.model} effort={choice.effort ?? (engine.prototype ? "medium" : "")} onModel={(m, e) => setChoice({ ...(m !== p.model ? { model: m } : {}), ...(e ? { effort: e } : {}) })} onSend={(o) => void engine.send(null, { ...o, projectId: p.id, ...choice }).then((id) => id && go(id))} />
            <h2>{t("Chats")}</h2>
            {mine.length ? <ul className="list">{mine.map((c) => <li key={c.id}><button type="button" onClick={() => go(c.id)}><b>{titleOf(c)}</b><small>{ago(c.updatedAt)}</small></button></li>)}</ul> : <p className="empty">{t("No chats yet. Write above to start the first one.")}</p>}
            <h2>{t("Artifacts")}</h2>
            {made.length ? <Gallery list={made} /> : <p className="empty">{t("What is made in this project shows up here.")}</p>}
          </div>
          <aside>
            <Editable id="edit-instructions" title={t("Instructions")} value={p.instructions} empty={t("None yet. Write the project's tone and rules.")} onSave={(v) => engine.updateProject(p.id, { instructions: v })} />
            <section><div className="head"><h2>{t("Files")}</h2><button type="button" className="link" onClick={() => pick.current?.click()}><FileUp size={16} />{t("Add")}</button></div>
              <input ref={pick} type="file" multiple hidden onChange={(e) => { engine.addFiles(p.id, [...(e.currentTarget.files ?? [])].map((f) => ({ name: f.name, bytes: f.size, file: f }))); e.currentTarget.value = ""; }} />
              {p.files.length ? <ul className="files">{p.files.map((f) => <li key={f.name}><FileText size={18} /><span>{f.name}<small>{f.status === "indexed" ? size(f.bytes) : t("{size}, saved but its content isn't read", { size: size(f.bytes) })}</small></span><button type="button" className="icon small" aria-label={t("Delete {name}", { name: f.name })} title={t("Delete")} onClick={() => engine.removeFile(p.id, f.name)}><Trash2 size={16} /></button></li>)}</ul> : <p className="text empty">{t("No files yet.")}</p>}
              <p className="fine">{t("The agent looks for the parts that fit, instead of reading everything every time.")}</p></section>
            <Editable id="edit-notes" title={t("Agent's notes")} value={p.notes} empty={t("The agent writes here by itself, in English.")} onSave={(v) => engine.setNotes(p.id, v)} note={t("For this project only.")} />
            <section><div className="head"><h2>{t("Chat memory")}</h2></div><p className="text">{t("Still mixed: the agent can remember your chats from other projects.")}</p><p><Missing>{t("Nouride can't separate this yet")}</Missing></p></section>
          </aside>
        </div>
      </div>
    </div>
  );
}
