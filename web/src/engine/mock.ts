/**
 * The mock engine: holds sample data and pretends to work, so the interface can be tried without a VPS.
 * Its events follow the order of Nouride's event stream: step starts, step ends, waiting for approval, answer streaming, done.
 */
import { EFFORTS, MODELS, type Artifact, type Chat, type Engine, type Project, type SendInput, type State, type Step, type Turn } from "./types";
import { seed } from "./seed";
import billPage from "../samples/bill1.html?raw";

const KEY = "ximora-prototype-1";
const FIELD = "width:100%;height:50px;border:2px solid #1c2b05;border-radius:8px;background:#fff;color:#1c2b05;font:700 18px Verdana,sans-serif;padding:0 12px";
const tagihan2 = billPage
  .replace("<!--EXTRA-->", `<label for="step">Bulatkan ke atas</label><select id="step" style="${FIELD}"><option value="1000">Kelipatan 1.000</option><option value="5000">Kelipatan 5.000</option><option value="0">Jangan dibulatkan</option></select>`)
  .replace("background:#e9f7c9", "background:#cfeaff");

class Stopped extends Error {}
interface Job { stopped: boolean; wake?: () => void; answer?: (d: string) => void }
const id = (p: string) => `${p}-${Date.now().toString(36)}${Math.random().toString(36).slice(2, 5)}`;

function load(): State {
  try {
    const kept = JSON.parse(localStorage.getItem(KEY) ?? "null") as State | null;
    if (kept?.chats && kept.projects && kept.artifacts) {
      // Whatever was running when the page closed is marked as cut off, like an `interrupted` turn.
      for (const c of kept.chats) for (const t of c.turns) if (t.status === "running") t.status = "interrupted";
      return { ...kept, phase: "ready", notice: undefined, efforts: EFFORTS };
    }
  } catch { /* browser storage may be blocked */ }
  return seed();
}

export function mockEngine(): Engine {
  let state = load();
  const subs = new Set<() => void>();
  const running = new Map<string, Job>();
  let saving: ReturnType<typeof setTimeout> | undefined;

  const commit = (next: State) => {
    state = next;
    subs.forEach((f) => f());
    clearTimeout(saving);
    saving = setTimeout(() => { try { localStorage.setItem(KEY, JSON.stringify(state)); } catch { /* that's fine */ } }, 300);
  };
  const editChat = (cid: string, f: (c: Chat) => Chat) => commit({ ...state, chats: state.chats.map((c) => (c.id === cid ? f(c) : c)) });
  const editTurn = (cid: string, tid: string, f: (t: Turn) => Turn) => editChat(cid, (c) => ({ ...c, turns: c.turns.map((t) => (t.id === tid ? f(t) : t)) }));
  const editArtifact = (aid: string, f: (a: Artifact) => Artifact) => commit({ ...state, artifacts: state.artifacts.map((a) => (a.id === aid ? f(a) : a)) });
  const editProject = (pid: string, f: (p: Project) => Project) => commit({ ...state, projects: state.projects.map((p) => (p.id === pid ? { ...f(p), updatedAt: Date.now() } : p)) });

  async function work(cid: string, tid: string, input: SendInput) {
    const job: Job = { stopped: false };
    running.set(cid, job);
    const wait = (ms: number) => new Promise<void>((ok, no) => {
      if (job.stopped) return no(new Stopped());
      const t = setTimeout(ok, ms);
      job.wake = () => { clearTimeout(t); no(new Stopped()); };
    });
    const step = async (s: Omit<Step, "id" | "state">, ms: number, grow?: (k: number) => string) => {
      const sid = id("s");
      editTurn(cid, tid, (t) => ({ ...t, steps: [...t.steps, { ...s, detail: grow ? grow(0) : undefined, id: sid, state: "run" }] }));
      const parts = grow ? 8 : 1;
      for (let i = 1; i <= parts; i++) {
        await wait(ms / parts);
        if (grow) editTurn(cid, tid, (t) => ({ ...t, steps: t.steps.map((x) => (x.id === sid ? { ...x, detail: grow(i / parts) } : x)) }));
      }
      editTurn(cid, tid, (t) => ({ ...t, steps: t.steps.map((x) => (x.id === sid ? { ...x, state: "ok", ms, detail: s.detail ?? x.detail } : x)) }));
    };
    const say = async (text: string) => {
      const words = text.split(/(?<=\s)/);
      for (let i = 0; i < words.length; i += 2) {
        editTurn(cid, tid, (t) => ({ ...t, reply: t.reply + words.slice(i, i + 2).join("") }));
        await wait(45);
      }
    };
    const writing = (kb: number) => (k: number) => `${(kb * k).toFixed(1).replace(".", ",")} KB`;
    const chat = () => state.chats.find((c) => c.id === cid)!;
    const q = input.text.toLowerCase();

    try {
      await wait(500);
      const target = state.artifacts.find((a) => a.id === (input.artifactId ?? chat().activeArtifact));
      const wantsEdit = !!input.pointed || /(ubah|ganti|tambah|warna|bulat|perbaiki|revisi)/.test(q);

      if (/(hapus|bersih|jalankan|install|server|disk|\blogs?\b)/.test(q)) {
        await step({ kind: "run", text: "Cek ukuran folder log", detail: "du -sh ~/logs\n3,4G" }, 1200);
        const aid = id("ap");
        editTurn(cid, tid, (t) => ({ ...t, approval: { id: aid, title: "Mau menghapus log yang lebih tua dari 30 hari", command: "find ~/logs -name '*.log' -mtime +30 -delete" } }));
        const decision = await new Promise<string>((ok, no) => { job.answer = ok; job.wake = () => no(new Stopped()); });
        if (decision === "deny") await say("Oke, nggak aku hapus. Log-nya masih utuh, 3,4 GB.\n\nKalau mau, aku bisa daftar dulu file mana yang paling besar.");
        else {
          await step({ kind: "run", text: "Hapus log lama", detail: "find ~/logs -name '*.log' -mtime +30 -delete" }, 1500);
          await say("Beres. Log lama udah dihapus, foldernya sekarang 0,6 GB." + (decision === "allow-always" ? "\n\nPerintah ini nggak bakal nanya lagi. Izinnya bisa kamu cabut kapan aja." : ""));
        }
      } else if (target && wantsEdit) {
        const last = target.versions.at(-1)!, first = last.pages[0]!;
        const bill = target.id.startsWith("bagi-tagihan") && first.html.includes("<!--EXTRA-->");
        await step({ kind: "read", text: "Baca versi terakhir dan perubahan tanganmu", detail: `${first.path}, versi ${last.n}` }, 900);
        if (input.pointed) await step({ kind: "think", text: `Cari bagian “${input.pointed.label}”` }, 900);
        await step({ kind: "write", text: `Ubah ${first.path}` }, 2600, writing(first.html.length / 1024));
        const n = last.n + 1;
        const html = bill ? tagihan2 : first.html.replace("</body>", `<p style="margin:0;padding:12px 20px;background:#111;color:#fff;font:14px sans-serif">Contoh perubahan dari agent, versi ${n}</p></body>`);
        editArtifact(target.id, (a) => ({ ...a, updatedAt: Date.now(), versions: [...a.versions, { n, at: Date.now(), by: "agent", note: input.text.slice(0, 60) || "Diubah agent", pages: last.pages.map((p, i) => (i ? p : { ...p, html })) }] }));
        editTurn(cid, tid, (t) => ({ ...t, artifacts: [{ id: target.id, version: n }] }));
        await say(bill ? "Udah aku tambahin pembulatan ke atas, dan lebihnya dihitung jadi tip. Warnanya aku ganti biru muda.\n\nVersi sebelumnya masih ada di **Versi** kalau mau balik." : `Udah aku ubah, sekarang versi ${n}. Di prototipe ini perubahannya cuma contoh: satu baris di bagian bawah halaman pertama.\n\nVersi sebelumnya tetap bisa dibuka.`);
      } else if (/(bikin|buat|rancang|halaman|kalkulator|aplikasi)/.test(q) && !/(rencana|jadwal|liburan)/.test(q)) {
        await step({ kind: "think", text: "Tentukan isi dan urutan halamannya" }, 1400);
        const aid = id("bagi-tagihan");
        await step({ kind: "write", text: "Tulis index.html" }, 3200, writing(billPage.length / 1024));
        await step({ kind: "run", text: "Cek halamannya", detail: "nouride artifact check\nTidak ada masalah" }, 900);
        commit({ ...state, artifacts: [{ id: aid, projectId: chat().projectId, chatId: cid, name: "Bagi tagihan", kind: "Kalkulator", updatedAt: Date.now(), versions: [{ n: 1, at: Date.now(), by: "agent", note: "Versi pertama", pages: [{ path: "index.html", title: "Bagi tagihan", html: billPage }] }] }, ...state.artifacts] });
        editChat(cid, (c) => ({ ...c, activeArtifact: aid }));
        editTurn(cid, tid, (t) => ({ ...t, artifacts: [{ id: aid, version: 1 }] }));
        const asked = /(tagih|patungan|bagi)/.test(q) ? "" : "Mesin tiruan ini cuma bisa bikin satu contoh, jadi yang keluar pembagi tagihan.\n\n";
        await say(`${asked}Isi total dan jumlah orangnya, bagiannya langsung kehitung.\n\nMau ada yang diubah? Tekan **Tunjuk** di panel, terus pilih bagian yang kamu maksud.`);
      } else if (/(rencana|jadwal|pilih|mending|liburan)/.test(q)) {
        await say("Bisa. Biar pas, aku perlu tahu satu hal dulu.");
        editTurn(cid, tid, (t) => ({ ...t, question: { text: "Kamu maunya yang kayak gimana?", choices: ["Santai, dikit aja", "Padat, semua masuk", "Terserah kamu"] } }));
      } else {
        const p = state.projects.find((x) => x.id === chat().projectId);
        if (p?.files.length) await step({ kind: "search", text: "Cari di file proyek", detail: p.files.map((f) => f.name).join("\n") }, 1100);
        await say(`Ini jawaban contoh, soalnya prototipe ini belum nyambung ke Nouride.${p ? `\n\nKalau udah nyambung, jawabannya bakal ikut instruksi dan file proyek **${p.name}**.` : ""}\n\nYang bisa kamu coba sekarang:\n\n- **Artifact:** tulis “bikin kalkulator bagi tagihan”, lalu minta diubah.\n- **Izin:** tulis “bersihin log di server”.\n- **Pilihan:** tulis “rencana liburan akhir tahun”.`);
      }
      const steers = chat().turns.find((t) => t.id === tid)?.steers;
      if (steers?.length) await say(`\n\nPesan susulanmu juga udah kebaca: “${steers.at(-1)}”.`);
      editTurn(cid, tid, (t) => ({ ...t, status: "done", endedAt: Date.now() }));
    } catch (e) {
      if (!(e instanceof Stopped)) throw e;
      editTurn(cid, tid, (t) => ({ ...t, status: "cancelled", endedAt: Date.now(), steps: t.steps.map((s) => (s.state === "run" ? { ...s, state: "fail" } : s)) }));
    } finally {
      if (running.get(cid) === job) running.delete(cid);
      editChat(cid, (c) => ({ ...c, updatedAt: Date.now() }));
    }
  }

  const engine: Engine = {
    prototype: true,
    get: () => state,
    openChat() {}, greet() {}, openProject() {}, openGallery() {}, dismiss() {},
    search: async () => null,
    subscribe: (f) => { subs.add(f); return () => { subs.delete(f); }; },
    async send(cid, input) {
      const old = cid ? state.chats.find((c) => c.id === cid) : undefined;
      const last = old?.turns.at(-1);
      if (cid && last?.status === "running") {
        editTurn(cid, last.id, (t) => ({ ...t, steers: [...(t.steers ?? []), input.text] }));
        return cid;
      }
      const chatId = old?.id ?? id("c");
      const model = old?.model ?? input.model ?? state.projects.find((p) => p.id === input.projectId)?.model ?? "deepseek-v4-pro";
      const turn: Turn = { id: id("t"), prompt: input.text, files: input.files?.map(({ name, bytes }) => ({ name, bytes })), pointed: input.pointed?.label, steps: [], reply: "", status: "running", model, startedAt: Date.now() };
      if (old) editChat(chatId, (c) => ({ ...c, updatedAt: Date.now(), turns: [...c.turns, turn] }));
      else commit({ ...state, chats: [{ id: chatId, projectId: input.projectId ?? null, title: input.text.slice(0, 60) || input.files?.[0]?.name || "Obrolan baru", updatedAt: Date.now(), model, effort: input.effort ?? "medium", loaded: true, turns: [turn] }, ...state.chats] });
      void work(chatId, turn.id, input);
      return chatId;
    },
    stop(cid) { const j = running.get(cid); if (j) { j.stopped = true; j.wake?.(); } },
    answer(cid, aid, decision) {
      editChat(cid, (c) => ({ ...c, turns: c.turns.map((t) => (t.approval?.id === aid ? { ...t, approval: { ...t.approval, answer: decision } } : t)) }));
      running.get(cid)?.answer?.(decision);
    },
    choose(cid, choice) {
      const t = state.chats.find((c) => c.id === cid)?.turns.at(-1);
      if (!t?.question || t.status === "running") return;
      editTurn(cid, t.id, (x) => ({ ...x, question: { ...x.question!, picked: choice } }));
      void engine.send(cid, { text: choice });
    },
    setModel: (cid, model, effort) => editChat(cid, (c) => ({ ...c, model, effort })),
    deleteChat(cid) { engine.stop(cid); commit({ ...state, chats: state.chats.filter((c) => c.id !== cid), artifacts: state.artifacts.map((a) => (a.chatId === cid ? { ...a, chatId: null } : a)) }); },
    pin: (cid) => editChat(cid, (c) => ({ ...c, pinned: !c.pinned })),
    async createProject({ exec: _, ...p }) { const pid = id("p"); commit({ ...state, models: { ...state.models, [pid]: MODELS }, projects: [{ ...p, id: pid, notes: "", files: [], loaded: true, updatedAt: Date.now() }, ...state.projects] }); return pid; },
    updateProject: (pid, patch) => editProject(pid, (p) => ({ ...p, ...patch })),
    addFiles: (pid, files) => editProject(pid, (p) => ({ ...p, files: [...p.files.filter((f) => !files.some((n) => n.name === f.name)), ...files.map((f) => ({ name: f.name, bytes: f.bytes, status: /\.(png|jpe?g|gif|webp|mp4|mp3|zip)$/i.test(f.name) ? ("listed" as const) : ("indexed" as const) }))] })),
    removeFile: (pid, name) => editProject(pid, (p) => ({ ...p, files: p.files.filter((f) => f.name !== name) })),
    setNotes: (pid, notes) => editProject(pid, (p) => ({ ...p, notes })),
    saveEdit: (aid, path, html) => editArtifact(aid, (a) => { const last = a.versions.at(-1)!; return { ...a, updatedAt: Date.now(), versions: [...a.versions, { n: last.n + 1, at: Date.now(), by: "kamu", note: "Kata-kata diubah langsung", pages: last.pages.map((p) => (p.path === path ? { ...p, html } : p)) }] }; }),
    restore: (aid, n) => editArtifact(aid, (a) => { const v = a.versions.find((x) => x.n === n); return v ? { ...a, updatedAt: Date.now(), versions: [...a.versions, { ...v, n: a.versions.at(-1)!.n + 1, at: Date.now(), by: "kamu", note: `Balik ke versi ${n}` }] } : a; }),
    share: (aid, days, password) => editArtifact(aid, (a) => ({ ...a, share: { until: Date.now() + days * 86_400_000, password: !!password } })),
    unshare: (aid) => editArtifact(aid, (a) => ({ ...a, share: undefined })),
    reset() { running.forEach((j) => { j.stopped = true; j.wake?.(); }); running.clear(); commit(seed()); },
  };
  return engine;
}
