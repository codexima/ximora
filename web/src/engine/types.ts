/**
 * Bentuk data yang dipakai tampilan, dan kontrak ke mesinnya.
 *
 * Namanya sengaja dekat dengan Nouride (turn, step, approval), supaya mesin aslinya nanti tinggal mengisi bentuk ini.
 * Rute di komentar ada di bawah /api/control milik Nouride, dibaca dari repo di commit 99aca87.
 */

export type StepState = "run" | "ok" | "fail";

/** Satu langkah kerja: `tool` / `tool_done` di event stream, berpasangan lewat callId. */
export interface Step {
  id: string;
  kind: "think" | "read" | "write" | "run" | "search" | "note";
  text: string;
  detail?: string;
  state: StepState;
  ms?: number;
}

/** Izin yang ditunggu: `waiting` di event stream, dijawab lewat POST /approvals/:id/{allow-once,allow-always,deny}. */
export interface Approval {
  id: string;
  title: string;
  command: string;
  /** "Izinkan seterusnya" cuma ditawarkan kalau ada gunanya. */
  grantable?: boolean;
  answer?: "allow-once" | "allow-always" | "deny";
}

/** Pertanyaan berpilihan dari agent (`question` di sebuah turn). */
export interface Question {
  text: string;
  choices: string[];
  picked?: string;
}

export interface FileRef {
  name: string;
  bytes: number;
  /** Isinya, selama belum diunggah. */
  file?: File;
  url?: string;
}

/** Bagian artifact yang ditunjuk: nama buat dibaca, dan rinciannya buat agent. */
export interface Pointed {
  label: string;
  detail?: string;
}

export interface Turn {
  id: string;
  prompt: string;
  files?: FileRef[];
  /** Elemen artifact yang ditunjuk waktu bertanya. */
  pointed?: string;
  /** Dimulai Nouride sendiri, bukan diketik: jadwal, atau kerjaan latar yang selesai. */
  auto?: boolean;
  steps: Step[];
  /** Pesan yang dikirim selagi agent bekerja (`steer`). */
  steers?: string[];
  reply: string;
  status: "running" | "done" | "failed" | "cancelled" | "interrupted";
  error?: string;
  /** Yang sedang terjadi sekarang, dari frame `thinking` dan `output`. */
  now?: string;
  model: string;
  startedAt: number;
  endedAt?: number;
  approval?: Approval;
  question?: Question;
  /** Kartu artifact di bawah jawaban. */
  artifacts?: { id: string; version?: number }[];
  /** File yang dikirim balik agent. */
  out?: FileRef[];
}

export interface Chat {
  id: string;
  /** null: agent utama. Selain itu proyeknya, alias agent-nya. Tidak bisa pindah setelah obrolan dibuat. */
  projectId: string | null;
  title: string;
  updatedAt: number;
  pinned?: boolean;
  model: string;
  effort: string;
  turns: Turn[];
  /** Riwayatnya sudah diambil. */
  loaded: boolean;
  busy?: boolean;
  waiting?: boolean;
  /** Terjadi di Telegram atau lainnya: dibaca di sini, dibalas di sana. */
  readOnly?: boolean;
  /** Artifact yang sedang aktif di obrolan ini: GET/PUT /sessions/:id/artifact. */
  activeArtifact?: string;
}

/** Proyek = satu agent Nouride ditambah satu koleksi knowledge yang cuma dibaca agent itu. */
export interface Project {
  id: string;
  name: string;
  about: string;
  /** SOUL.md agent-nya. */
  instructions: string;
  /** MEMORY.md agent-nya: catatan yang dia tulis sendiri. */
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
  kind: string;
  updatedAt?: number;
  /** Kosong pada mesin asli: Nouride cuma menyimpan versi terakhir. */
  versions: ArtifactVersion[];
  /** Diisi mesin asli: di mana halamannya, dan apa saja isinya. */
  remote?: RemotePlace;
  /** sources.json di folder artifact. */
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
  /** `gate`: sesi Cloudflare Access habis. `login`: sesi Nouride habis. */
  phase: "loading" | "ready" | "gate" | "login" | "down";
  /** Alirannya putus dan sedang dicoba lagi. Yang sudah tampil tetap terbaca. */
  offline?: boolean;
  /** Kabar singkat di atas layar: gagal simpan, ditolak, dan semacamnya. */
  notice?: string;
  /** Nama dan model agent utama. */
  main: { name: string; model: string };
  /** Pilihan model per proyek; "" untuk agent utama. */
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
  /** Artifact yang lagi terbuka di panel waktu pesan dikirim. */
  artifactId?: string;
}

/** Semua yang boleh dilakukan tampilan ke mesinnya. Sekarang diisi `mock.ts`, nanti `nouride.ts`. */
export interface Engine {
  get(): State;
  subscribe(fn: () => void): () => void;
  /** Ada pada mesin asli saja: jalur ke bingkai dan isi artifact. */
  remote?: RemoteArtifacts;
  prototype: boolean;
  /** Coba masuk lagi tanpa memuat ulang halaman. */
  retry?(): void;

  /** GET /sessions/:id/turns, /chat/choices */
  openChat(id: string): void;
  /** GET /agents/:id/files/*, /knowledge, dan artifact milik agent-nya */
  openProject(id: string): void;
  /** Daftar per agent, digabung */
  openGallery(): void;
  /** GET /sessions?q= ; null: cari di yang sudah ada saja */
  search(q: string): Promise<string[] | null>;
  dismiss(): void;

  /** POST /chat/upload lalu POST /chat/send; jawabannya datang dari GET /events/stream. Balikannya id obrolan. */
  send(chatId: string | null, input: SendInput): Promise<string | null>;
  /** POST /stop */
  stop(chatId: string): void;
  /** POST /approvals/:id/:decision */
  answer(chatId: string, approvalId: string, decision: "allow-once" | "allow-always" | "deny"): void;
  /** Dikirim sebagai pesan biasa lewat POST /chat/send */
  choose(chatId: string, choice: string): void;
  /** POST /chat/choices */
  setModel(chatId: string, model: string, effort: string): void;
  /** DELETE /sessions/:id */
  deleteChat(chatId: string): void;
  /** Belum ada di Nouride: disimpan di browser. */
  pin(chatId: string): void;

  /** POST /setup/agent, lalu POST /knowledge dengan agents: [id] */
  createProject(input: Pick<Project, "name" | "about" | "instructions" | "model"> & { exec: boolean }): Promise<string | null>;
  /** POST /agents/:id/files/SOUL.md, /agents/:id/name, /agents/:id/headline, /agents/:id/model */
  updateProject(id: string, patch: Partial<Pick<Project, "name" | "about" | "instructions" | "model">>): void;
  /** POST /knowledge/:id/documents */
  addFiles(projectId: string, files: FileRef[]): void;
  /** DELETE /knowledge/:id/documents?path= */
  removeFile(projectId: string, name: string): void;
  /** POST /agents/:id/files/MEMORY.md */
  setNotes(projectId: string, notes: string): void;

  /** POST /artifacts/edit: kata-kata yang diubah langsung di halamannya. */
  saveEdit(artifactId: string, path: string, html: string): void;
  /** Belum ada di Nouride: riwayat versi. */
  restore(artifactId: string, version: number): void;
  /** POST /artifacts/shares dan /artifacts/shares/revoke */
  share(artifactId: string, days: number, password: string): void;
  unshare(artifactId: string): void;
  revoke?(artifactId: string, linkId: string): void;

  /** Cuma di prototipe. */
  reset(): void;
}

/** Yang dipakai panel artifact buat bicara dengan Nouride. Jalurnya relatif ke folder agent. */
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
  { id: "low", name: "Ringan" },
  { id: "medium", name: "Sedang" },
  { id: "high", name: "Dalam" },
];
const LEVEL: Record<string, string> = { none: "Tanpa mikir", minimal: "Minim", low: "Ringan", medium: "Sedang", high: "Dalam", xhigh: "Lebih dalam", max: "Paling dalam" };
export const effortName = (id: string) => LEVEL[id] ?? id;
/** `deepseek/deepseek-v4-pro` jadi `Deepseek v4 pro` kalau namanya tidak dikenal. */
export const modelName = (id: string) => {
  const known = MODELS.find((m) => m.id === id || id.endsWith(`/${m.id}`));
  if (known) return known.name;
  const last = id.split("/").pop()!.replace(/[-_]/g, " ");
  return last ? last[0]!.toUpperCase() + last.slice(1) : "Bawaan";
};
