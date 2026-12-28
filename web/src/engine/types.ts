/**
 * The data shapes that the interface uses, and its contract with the engine.
 *
 * Names stay close to Nouride (turn, step, approval) on purpose, so the real engine only has to fill in these shapes.
 * Routes in the comments are under Nouride's /api/control, read from the repository at commit 99aca87.
 */
import { t, word, type Said } from "../words.ts";

export type StepState = "run" | "ok" | "fail";

/** One work step: `tool` / `tool_done` in the event stream, paired by callId. */
export interface Step {
  id: string;
  kind: "think" | "read" | "write" | "run" | "search" | "note";
  text: string;
  detail?: string;
  state: StepState;
  ms?: number;
}

/** A pending approval: `waiting` in the event stream, answered through POST /approvals/:id/{allow-once,allow-always,deny}. */
export interface Approval {
  id: string;
  title: Said;
  command: string;
  /** "Allow always" is only offered when it has a use. */
  grantable?: boolean;
  answer?: "allow-once" | "allow-always" | "deny";
}

/** A question with choices from the agent (`question` on a turn). */
export interface Question {
  text: string;
  choices: string[];
  picked?: string;
}

export interface FileRef {
  name: string;
  bytes: number;
  /** Its content, until it is uploaded. */
  file?: File;
  url?: string;
}

/** The part of an artifact that was pointed at: a name to read, and the details for the agent. */
export interface Pointed {
  label: string;
  detail?: string;
}

export interface Turn {
  id: string;
  prompt: string;
  files?: FileRef[];
  /** The artifact element pointed at when asking. */
  pointed?: string;
  /** Started by Nouride itself, not typed: a schedule, or background work that finished. */
  auto?: boolean;
  steps: Step[];
  /** Messages sent while the agent works (`steer`). */
  steers?: string[];
  reply: string;
  status: "running" | "done" | "failed" | "cancelled" | "interrupted";
  error?: string;
  /** What is happening right now, from the `thinking` and `output` frames. */
  now?: string;
  model: string;
  startedAt: number;
  endedAt?: number;
  approval?: Approval;
  question?: Question;
  /** Artifact cards under the answer. */
  artifacts?: { id: string; version?: number }[];
  /** Files the agent sent back. */
  out?: FileRef[];
}

export interface Chat {
  id: string;
  /** null: the main agent. Otherwise its project, which is its agent. It can't move once the chat exists. */
  projectId: string | null;
  /** Empty while Nouride has no title for it yet. */
  title: string;
  updatedAt: number;
  pinned?: boolean;
  model: string;
  effort: string;
  turns: Turn[];
  /** Its history has been fetched. */
  loaded: boolean;
  busy?: boolean;
  waiting?: boolean;
  /** Happens in Telegram or elsewhere: read here, answered there. */
  readOnly?: boolean;
  /** The artifact currently active in this chat: GET/PUT /sessions/:id/artifact. */
  activeArtifact?: string;
}

/** A project = one Nouride agent plus one knowledge collection that only that agent reads. */
export interface Project {
  id: string;
  name: string;
  about: string;
  /** The agent's SOUL.md. */
  instructions: string;
  /** The agent's MEMORY.md: notes it writes itself. */
  notes: string;
  files: (FileRef & { status: "indexed" | "listed" | "unreadable" })[];
  model: string;
  loaded: boolean;
  updatedAt: number;
}

export interface ArtifactPage {
  path: string;
  title: string;
  html: string;
}

export interface ArtifactVersion {
  n: number;
  at: number;
  by: "agent" | "kamu";
  note: string;
  pages: ArtifactPage[];
}

export interface Artifact {
  id: string;
  projectId: string | null;
  chatId: string | null;
  name: string;
  /** `html`, `markdown`, `table`, `pdf`, `picture`, `video` or `audio`, as Nouride names it. */
  kind: string;
  updatedAt?: number;
  /** Empty on the real engine: Nouride only keeps the latest version. */
  versions: ArtifactVersion[];
  /** Filled by the real engine: where its page is, and what it contains. */
  remote?: RemotePlace;
  /** sources.json in the artifact's folder. */
  sources?: { file: string; rows: number; figures: { name: string; result: string; how: string }[] };
  share?: { id?: string; url?: string; until: number; password: boolean };
}

export interface RemotePlace {
  agent: string;
  path: string;
  pages: { path: string; kind: string }[];
  sha?: string;
  picture?: string;
}

export interface State {
  chats: Chat[];
  projects: Project[];
  artifacts: Artifact[];
  /** `gate`: the Cloudflare Access session expired. `login`: the Nouride session expired. */
  phase: "loading" | "ready" | "gate" | "login" | "down";
  /** The stream dropped and is being retried. What is on screen stays readable. */
  offline?: boolean;
  /** A short notice at the top of the screen: a failed save, a refusal, and the like. */
  notice?: Said;
  /** Name and model of the main agent. */
  main: { name: string; model: string };
  /** How each agent opens a new chat, in its own words; "" when it has none. Keyed like `models`, missing until it is read. */
  greetings: Record<string, string>;
  /** Model choices per project; "" for the main agent. */
  models: Record<string, Option[]>;
  efforts: Option[];
}

export interface Option { id: string; name: string; note?: string }

export interface SendInput {
  text: string;
  files?: FileRef[];
  projectId?: string | null;
  model?: string;
  effort?: string;
  pointed?: Pointed;
  /** The artifact open in the panel when the message was sent. */
  artifactId?: string;
}

/** Everything the interface may ask of its engine. `mock.ts` fills it for the prototype, `nouride.ts` for real. */
export interface Engine {
  get(): State;
  subscribe(fn: () => void): () => void;
  /** Only on the real engine: the way to the artifact's frame and content. */
  remote?: RemoteArtifacts;
  prototype: boolean;
  /** Tries to sign in again without reloading the page. */
  retry?(): void;

  /** GET /sessions/:id/turns, /chat/choices */
  openChat(id: string): void;
  /** GET /agents/:id/files/IDENTITY.md, for its greeting; null: the main agent */
  greet(projectId: string | null): void;
  /** GET /agents/:id/files/*, /knowledge, and the agent's artifacts */
  openProject(id: string): void;
  /** Lists per agent, combined */
  openGallery(): void;
  /** GET /sessions?q= ; null: search only what is already here */
  search(q: string): Promise<string[] | null>;
  dismiss(): void;

  /** POST /chat/upload then POST /chat/send; the answer arrives from GET /events/stream. Returns the chat id. */
  send(chatId: string | null, input: SendInput): Promise<string | null>;
  /** POST /stop */
  stop(chatId: string): void;
  /** POST /approvals/:id/:decision */
  answer(chatId: string, approvalId: string, decision: "allow-once" | "allow-always" | "deny"): void;
  /** Sent as an ordinary message through POST /chat/send */
  choose(chatId: string, choice: string): void;
  /** POST /chat/choices */
  setModel(chatId: string, model: string, effort: string): void;
  /** DELETE /sessions/:id */
  deleteChat(chatId: string): void;
  /** Not in Nouride yet: kept in the browser. */
  pin(chatId: string): void;

  /** POST /setup/agent, then POST /knowledge with agents: [id] */
  createProject(input: Pick<Project, "name" | "about" | "instructions" | "model"> & { exec: boolean }): Promise<string | null>;
  /** POST /agents/:id/files/SOUL.md, /agents/:id/name, /agents/:id/headline, /agents/:id/model */
  updateProject(id: string, patch: Partial<Pick<Project, "name" | "about" | "instructions" | "model">>): void;
  /** POST /knowledge/:id/documents */
  addFiles(projectId: string, files: FileRef[]): void;
  /** DELETE /knowledge/:id/documents?path= */
  removeFile(projectId: string, name: string): void;
  /** POST /agents/:id/files/MEMORY.md */
  setNotes(projectId: string, notes: string): void;

  /** POST /artifacts/edit: words changed directly on the page. */
  saveEdit(artifactId: string, path: string, html: string): void;
  /** Not in Nouride yet: version history. */
  restore(artifactId: string, version: number): void;
  /** POST /artifacts/shares and /artifacts/shares/revoke */
  share(artifactId: string, days: number, password: string): void;
  unshare(artifactId: string): void;
  revoke?(artifactId: string, linkId: string): void;

  /** Only in the prototype. */
  reset(): void;
}

/** What the artifact panel uses to talk to Nouride. Paths are relative to the agent's folder. */
export interface RemoteArtifacts {
  about(agent: string, path: string): Promise<{ title: string | null; kind: string; sha256: string; pages: { path: string; kind: string }[]; picture: string | null }>;
  view(agent: string, path: string, channel: string): Promise<string>;
  editView(agent: string, path: string, channel: string, shown?: string): Promise<string>;
  ids(agent: string, path: string): Promise<void>;
  edit(agent: string, path: string, edits: Edit[]): Promise<string>;
  text(agent: string, path: string): Promise<{ text: string; sha256: string; masked: boolean }>;
  saveText(agent: string, path: string, text: string, sha256: string): Promise<string>;
  sources(agent: string, path: string): Promise<{ files: { path: string; rows: number }[]; calculations: { name: string; result: string; how: string }[] }>;
  shares(agent: string, path: string): Promise<{ publicUrl: string | null; links: { id: string; url: string; expiresAt: number; password: boolean }[] }>;
  notice(e: unknown): void;
}
export interface Edit { id: string; before: string[]; after: string[] }

export const MODELS: Option[] = [
  { id: "deepseek-v4-pro", name: "DeepSeek V4 Pro", note: "Buat kerjaan yang butuh mikir" },
  { id: "deepseek-v4-flash", name: "DeepSeek V4 Flash", note: "Cepat, buat tanya jawab" },
  { id: "kimi-k3", name: "Kimi K3", note: "Dokumen panjang dan kode" },
];
export const EFFORTS: Option[] = [
  { id: "low", name: "Low" },
  { id: "medium", name: "Medium" },
  { id: "high", name: "High" },
];
const LEVEL: Record<string, string> = { none: word("No thinking"), minimal: word("Minimal"), low: word("Low"), medium: word("Medium"), high: word("High"), xhigh: word("Higher"), max: word("Highest") };
export const effortName = (id: string) => (LEVEL[id] ? t(LEVEL[id]) : id);
/** `deepseek/deepseek-v4-pro` becomes `Deepseek v4 pro` when the name isn't known. */
export const modelName = (id: string) => {
  const known = MODELS.find((m) => m.id === id || id.endsWith(`/${m.id}`));
  if (known) return known.name;
  const last = id.split("/").pop()!.replace(/[-_]/g, " ");
  return last ? last[0]!.toUpperCase() + last.slice(1) : t("Default");
};
