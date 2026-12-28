import { useEffect, useLayoutEffect, useRef, useState } from "preact/hooks";
import { ArrowDown, BookOpen, Brain, Check, ChevronRight, Copy, File as FileIcon, Info, MousePointerClick, PencilLine, Search, ShieldQuestion, Terminal } from "lucide-preact";
import { modelName, type Artifact, type Chat, type Engine, type Pointed, type Step, type Turn } from "../engine/types";
import { say, t } from "../words";
import { Markdown, Mascot, kindOf, seconds } from "./bits";
import { Composer } from "./Composer";
import { Thumb } from "./Frame";

const ICON: Record<Step["kind"], typeof Brain> = { think: Brain, read: BookOpen, write: PencilLine, run: Terminal, search: Search, note: Info };

function Steps({ turn }: { turn: Turn }) {
  const live = turn.status === "running";
  const [open, setOpen] = useState(false);
  const [, tick] = useState(0);
  useEffect(() => { if (!live) return; const t = setInterval(() => tick((n) => n + 1), 1000); return () => clearInterval(t); }, [live]);
  const now = turn.steps.at(-1);
  if (!turn.steps.length) return live && !turn.reply ? <p className="work"><Mascot is="working" size={44} />{turn.now ?? t("Thinking…")}</p> : null;
  const took = seconds((turn.endedAt ?? Date.now()) - turn.startedAt);
  return (
    <div className="steps">
      <button type="button" className="work" aria-expanded={open} onClick={() => setOpen(!open)}>
        {live && !(turn.approval && !turn.approval.answer) && <Mascot is="working" size={44} />}
        <span>{live && now?.state === "run" ? <>{now.text}{(turn.now ?? now.detail) && <small> · {turn.now ?? now.detail}</small>}</> : t("{n} steps, {time}", { n: turn.steps.length, time: took })}</span>
        <ChevronRight size={16} class={open ? "down" : ""} />
      </button>
      {open && <ol>{turn.steps.map((s) => { const I = ICON[s.kind]; return <li key={s.id} className={s.state}><I size={17} /><div><p>{s.text}{s.ms !== undefined && <small>{seconds(s.ms)}</small>}</p>{s.detail && <pre>{s.detail}</pre>}</div></li>; })}</ol>}
    </div>
  );
}

function ArtifactCard({ a, version, active, onOpen }: { a: Artifact; version?: number; active: boolean; onOpen(): void }) {
  const v = a.versions.find((x) => x.n === version) ?? a.versions.at(-1);
  return (
    <button type="button" className="card" aria-pressed={active} onClick={onOpen}>
      <Thumb a={a} html={v?.pages[0]!.html} />
      <span><b>{a.name}</b><small>{v ? t("{kind}, version {n}", { kind: kindOf(a), n: v.n }) : kindOf(a)}</small></span>
    </button>
  );
}

function TurnView({ turn, chat, engine, artifacts, open, onOpen }: { turn: Turn; chat: Chat; engine: Engine; artifacts: Artifact[]; open?: string; onOpen(id: string, version?: number): void }) {
  const [copied, setCopied] = useState(false);
  const ap = turn.approval, q = turn.question, live = turn.status === "running";
  return (
    <article className="turn">
      <div className="mine">
        {turn.pointed && <span className="chip on"><MousePointerClick size={15} />{turn.pointed}</span>}
        {turn.files?.map((f) => <span className="chip" key={f.name}><FileIcon size={15} />{f.name}</span>)}
        {turn.prompt && <p>{turn.prompt}</p>}
        {turn.auto && <small>{t("Started by the agent itself")}</small>}
      </div>
      <div className="theirs">
        <Steps turn={turn} />
        {turn.steers?.map((s, i) => <div className="mine steer" key={i}><p>{s}</p><small>{t("Added while it was working")}</small></div>)}
        {ap && !ap.answer && live && <p className="plea"><Mascot is="asking" size={52} />{t("The agent needs your approval.")}</p>}
        {ap && (
          <section className="ask" aria-label={t("Approval request")}>
            <h3><ShieldQuestion size={20} />{say(ap.title)}</h3>
            <pre>{ap.command}</pre>
            {ap.answer ? <p className="done">{ap.answer === "deny" ? t("You denied this") : ap.answer === "allow-once" ? t("You allowed this once") : t("You always allow this")}</p>
              : live ? <div className="acts"><button type="button" className="main" onClick={() => engine.answer(chat.id, ap.id, "allow-once")}>{t("Allow once")}</button>{ap.grantable !== false && <button type="button" onClick={() => engine.answer(chat.id, ap.id, "allow-always")}>{t("Always allow")}</button>}<button type="button" onClick={() => engine.answer(chat.id, ap.id, "deny")}>{t("Deny")}</button></div>
              : <p className="done">{t("No longer waiting")}</p>}
          </section>
        )}
        {turn.reply && <Markdown text={turn.reply} />}
        {q && (
          <section className="ask"><h3>{q.text}</h3><div className="acts">{q.choices.map((c) => <button key={c} type="button" aria-pressed={q.picked === c} disabled={!!q.picked || live} onClick={() => engine.choose(chat.id, c)}>{q.picked === c && <Check size={16} />}{c}</button>)}</div></section>
        )}
        {turn.artifacts?.map((x) => { const a = artifacts.find((y) => y.id === x.id); return a && <ArtifactCard key={x.id} a={a} version={x.version} active={open === a.id} onOpen={() => onOpen(a.id, x.version)} />; })}
        {turn.out && turn.out.length > 0 && <div className="chips">{turn.out.map((f, i) => f.url ? <a className="chip" key={i} href={f.url} target="_blank" rel="noreferrer"><FileIcon size={15} />{f.name}</a> : <span className="chip" key={i}>{f.name}</span>)}</div>}
        {turn.status === "failed" && <p className="note">{t("Failed: {reason}", { reason: turn.error ?? t("Nouride didn't say why.") })}</p>}
        {turn.status === "cancelled" && <p className="note">{t("You stopped this.")}</p>}
        {turn.status === "interrupted" && <p className="note">{t("Cut off partway. Send again to continue.")}</p>}
        {!live && turn.reply && (
          <div className="after">
            <button type="button" className="icon small" aria-label={t("Copy answer")} title={t("Copy answer")} onClick={() => navigator.clipboard.writeText(turn.reply).then(() => { setCopied(true); setTimeout(() => setCopied(false), 1500); }).catch(() => {})}>{copied ? <Check size={17} /> : <Copy size={17} />}</button>
            <small>{modelName(turn.model)}</small>
          </div>
        )}
      </div>
    </article>
  );
}

export function ChatView({ chat, engine, open, onOpen, pointed, onUnpoint }: { chat: Chat; engine: Engine; open?: string; onOpen(id: string, version?: number): void; pointed?: Pointed; onUnpoint(): void }) {
  const { artifacts, projects, models, efforts } = engine.get();
  const box = useRef<HTMLDivElement>(null), stick = useRef(true);
  const [away, setAway] = useState(false);
  const last = chat.turns.at(-1), busy = last?.status === "running";

  useLayoutEffect(() => { stick.current = true; const b = box.current; if (b) b.scrollTop = b.scrollHeight; }, [chat.id]);
  useLayoutEffect(() => { const b = box.current; if (b && stick.current) b.scrollTop = b.scrollHeight; });

  useEffect(() => engine.openChat(chat.id), [chat.id]);

  // A fresh artifact opens right away on a laptop; on a phone its card is enough.
  const seen = useRef(`${last?.id}:${last?.artifacts?.map((a) => `${a.id}/${a.version}`)}`);
  const mark = `${last?.id}:${last?.artifacts?.map((a) => `${a.id}/${a.version}`)}`;
  useEffect(() => {
    if (seen.current === mark) return;
    seen.current = mark;
    if (busy && last?.artifacts?.length && matchMedia("(min-width: 900px)").matches) onOpen(last.artifacts.at(-1)!.id);
  }, [mark]);

  return (
    <>
      <div className="thread" ref={box} onScroll={(e) => { const b = e.currentTarget, near = b.scrollHeight - b.scrollTop - b.clientHeight < 80; stick.current = near; setAway(!near); }}>
        <div className="col">{!chat.loaded && <p className="note">{t("Getting the chat…")}</p>}{chat.turns.map((t) => <TurnView key={t.id} turn={t} chat={chat} engine={engine} artifacts={artifacts} open={open} onOpen={onOpen} />)}</div>
      </div>
      <div className="dock">
        {away && <button type="button" className="tobottom" aria-label={t("To the newest message")} onClick={() => { const b = box.current!; b.scrollTo({ top: b.scrollHeight, behavior: "smooth" }); }}><ArrowDown size={19} /></button>}
        <div className="col">
          {chat.readOnly ? <p className="note">{t("This chat happens in another app. Here you can only read it; reply from there.")}</p> : <Composer id={chat.id} models={models[chat.projectId ?? ""] ?? []} efforts={efforts} prototype={engine.prototype} placeholder={busy ? t("Add something while it works") : pointed ? t("What should happen to this part?") : t("Reply")} busy={busy} pointed={pointed} onUnpoint={onUnpoint} focusOn={pointed}
            onSend={(o) => { stick.current = true; void engine.send(chat.id, { ...o, pointed, artifactId: open }); onUnpoint(); }} onStop={() => engine.stop(chat.id)}
            model={chat.model} effort={chat.effort} onModel={(m, e) => engine.setModel(chat.id, m, e)} project={projects.find((p) => p.id === chat.projectId)} />}
        </div>
      </div>
    </>
  );
}
