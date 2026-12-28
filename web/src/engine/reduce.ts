/**
 * From Nouride events to the `Turn` that gets drawn. Pure, without network access, so it is easy to test.
 * History (`/sessions/:id/turns`) and the live stream (`/events/stream`) go through the same `stepsOf`, so a reload
 * doesn't change what was already visible.
 */
import { tell } from "../words.ts";
import type { Approval, Step, Turn } from "./types";
import type { Row, WireApproval, WireStep, WireTurn } from "./wire";

const STEP_KINDS = new Set(["reasoning", "tool", "tool_done", "note", "waiting", "steer", "steer_reply", "retry", "compact"]);

function kindOf(name = "", like = ""): Step["kind"] {
  const n = `${like || name}`.toLowerCase();
  if (/write|edit|patch/.test(n)) return "write";
  if (/search|memory|knowledge|find|grep/.test(n)) return "search";
  if (/read|fetch|open|list/.test(n)) return "read";
  return "run";
}

/** `/artifacts/<agent>/<path>` on a step that writes a page. */
export function artifactOfPage(page?: string): { agent: string; path: string } | null {
  const m = /^\/artifacts\/([^/?#]+)\/([^?#]+)$/.exec(page ?? "");
  if (!m) return null;
  try { return { agent: decodeURIComponent(m[1]!), path: m[2]!.split("/").map(decodeURIComponent).join("/") }; } catch { return null; }
}
/** One artifact is one folder: `artifacts/<name>/…`, or else the file itself. */
export function artifactId(agent: string, path: string) {
  const parts = path.split("/");
  return `${agent}:${parts[0] === "artifacts" && parts.length > 2 ? parts[1] : path}`;
}

export function stepsOf(list: WireStep[], ended: boolean): { steps: Step[]; steers: string[]; pages: string[]; waits?: string } {
  const steps: Step[] = [], steers: string[] = [], pages: string[] = [], open = new Map<string, { step: Step; at: number }>();
  let waits: string | undefined;
  for (const s of list) {
    const base = { id: `${s.seq}`, state: "ok" as const, text: s.text };
    if (s.kind === "tool") {
      const step: Step = { ...base, kind: kindOf(s.name, s.like), state: "run" };
      steps.push(step);
      if (s.callId) open.set(s.callId, { step, at: s.at });
    } else if (s.kind === "tool_done") {
      const was = s.callId ? open.get(s.callId) : undefined;
      // `exit` is a command that ran and answered no, not a failure of the tool.
      const failed = s.outcome ? !["ok", "exit"].includes(s.outcome) : !!s.error;
      if (was) { was.step.state = failed ? "fail" : "ok"; was.step.detail = s.text; was.step.ms = Math.max(0, s.at - was.at); open.delete(s.callId!); }
      else steps.push({ ...base, kind: kindOf(s.name), state: failed ? "fail" : "ok", ms: s.ms });
      if (s.page) pages.push(s.page);
      waits = undefined;
    } else if (s.kind === "steer") steers.push(s.text.replace(/^✎ /, ""));
    else if (s.kind === "waiting") { waits = s.approvalId; steps.push({ ...base, kind: "note" }); }
    else if (s.kind === "reasoning") steps.push({ ...base, kind: "think", text: s.text.split("\n")[0]!.slice(0, 160), detail: s.text.length > 160 || s.text.includes("\n") ? s.text : undefined });
    else if (s.kind !== "steer_reply") steps.push({ ...base, kind: "note" });
  }
  if (ended) for (const { step } of open.values()) step.state = "fail";
  return { steps, steers, pages, waits };
}

/** The `Greeting:` line of an agent's IDENTITY.md, beside the `Name:` and `Headline:` that Nouride keeps there. Shown as plain text, and cut when it is no longer a greeting. */
export function greetingIn(identity?: string): string {
  const line = (identity ?? "").split("\n").map((l) => l.replace(/^\s*[-*+]\s+/, "").replace(/\*\*|__/g, "").trim()).find((l) => /^greeting\s*:/i.test(l));
  const text = line?.slice(line.indexOf(":") + 1).trim() ?? "";
  return text.length > 120 ? `${text.slice(0, 119).trimEnd()}…` : text;
}

export function cardsOf(pages: string[]): { id: string; agent: string; path: string }[] {
  const seen = new Map<string, { id: string; agent: string; path: string }>();
  for (const p of pages) { const a = artifactOfPage(p); if (a) { const id = artifactId(a.agent, a.path); if (!seen.has(id)) seen.set(id, { id, ...a }); } }
  return [...seen.values()];
}

const STATUS: Record<string, Turn["status"]> = { running: "running", done: "done", failed: "failed", cancelled: "cancelled", interrupted: "interrupted" };

/** One turn from history. */
export function turnOf(t: WireTurn, fileUrl: (path: string) => string): Turn {
  const { steps, steers, pages } = stepsOf(t.steps, t.status !== "running");
  const file = (f: NonNullable<WireTurn["attachments"]>[number]) => ({ name: f.name, bytes: f.bytes ?? 0, url: f.url && fileUrl(f.url) });
  return {
    id: t.id, prompt: t.system ? "" : t.prompt, auto: t.system, steps, steers, reply: t.reply, status: STATUS[t.status] ?? "done", error: t.error, model: t.model ?? "",
    startedAt: t.startedAt, endedAt: t.endedAt, question: t.question && { ...t.question }, artifacts: cardsOf(pages).map(({ id }) => ({ id })),
    files: t.attachments?.filter((f) => f.direction === "in").map(file), out: t.attachments?.filter((f) => f.direction === "out").map(file),
  };
}

/** A running turn, assembled from its rows. The same row may arrive twice (replay, reconnect). */
export class Live {
  private rows = new Map<number, WireStep>();
  private seq = 0;
  reply = ""; prompt = ""; messageId?: string; model = ""; startedAt = 0; endedAt?: number; error?: string; status: Turn["status"] = "running"; auto = false;
  /** Someone else's work in the same chat (`via` at its start): not part of the conversation. */
  aside = false;
  readonly id: string;
  constructor(id: string) { this.id = id; }

  take(row: Row): boolean {
    if (row.seq <= this.seq) return false;
    this.seq = row.seq;
    this.startedAt ||= row.at;
    const d = row.data as Record<string, never> & { [k: string]: unknown };
    if (row.kind === "turn") {
      if (d.phase === "start") { this.prompt = String(d.prompt ?? ""); this.messageId = d.messageId as string | undefined; this.startedAt = row.at; this.aside = typeof d.via === "string"; this.auto = !d.senderId; }
      else {
        this.status = d.phase === "note" ? "done" : (STATUS[String(d.status)] ?? "done");
        this.endedAt = row.at; this.error = d.error as string | undefined; this.model = String(d.model ?? "");
        if (d.prompt && !this.prompt) this.prompt = String(d.prompt);
        const whole = String(d.reply ?? "");
        // The reply in the last row is cut at 4,000 characters: use it only when it is complete.
        if (whole && (d.replyChars === undefined || Number(d.replyChars) === whole.length)) this.reply = whole;
      }
    } else if (row.kind === "reply") this.reply = this.reply.slice(0, Number(d.from)) + String(d.text);
    else if (row.kind === "unstep") for (const n of (d.steps as number[] | undefined) ?? []) this.rows.delete(n);
    else if (STEP_KINDS.has(row.kind)) this.rows.set(Number(d.step), { ...(d as unknown as WireStep), seq: Number(d.step), at: row.at, kind: row.kind, text: String(d.text ?? "") });
    return true;
  }
  read() { return stepsOf([...this.rows.values()].sort((a, b) => a.seq - b.seq), this.status !== "running"); }
}

export function approvalOf(a: WireApproval): Approval {
  const p = a.preview;
  const what = p?.kind === "command" ? p.command : p?.hunk ? p.hunk.map((h) => `${h.sign} ${h.text}`).join("\n") : p?.path ?? p?.json;
  const verb = { command: tell("Wants to run a command"), new_file: tell("Wants to create a new file"), overwrite: tell("Wants to overwrite a file"), edit: p?.path ? tell("Wants to change {path}", { path: p.path }) : tell("Wants to change a file") }[p?.kind ?? ""];
  return { id: a.id, title: verb ?? tell("Wants to use {tool}", { tool: a.tool }), command: [what, a.reason].filter(Boolean).join("\n\n"), grantable: a.grantable !== false };
}
