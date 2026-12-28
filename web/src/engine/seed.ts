/** Sample data. Every name, number and conversation is made up. */
import { EFFORTS, MODELS, type State, type Turn } from "./types";
import menu from "../samples/menu-index.html?raw";
import recap from "../samples/menu-recap.html?raw";
import budget from "../samples/budget.html?raw";
import hangul from "../samples/hangul.html?raw";
import outline from "../samples/outline.html?raw";

const MIN = 60_000, HOUR = 60 * MIN, DAY = 24 * HOUR;

export function seed(now = Date.now()): State {
  let n = 0;
  const turn = (ago: number, took: number, t: Partial<Turn> & Pick<Turn, "prompt" | "reply">): Turn => ({
    id: `t-seed-${++n}`, steps: [], status: "done", model: "deepseek-v4-pro", startedAt: now - ago, endedAt: now - ago + took, ...t,
  });

  return {
    phase: "ready", main: { name: "Agent utama", model: "deepseek-v4-pro" }, greetings: { "": "", warung: "Mau bikin apa buat warung hari ini?", paper: "", korea: "" }, models: Object.fromEntries(["", "warung", "paper", "korea"].map((k) => [k, MODELS])), efforts: EFFORTS,
    projects: [
      {
        id: "warung", name: "Warung Mbok Sri", about: "Menu, promosi, dan catatan jualan", model: "deepseek-v4-pro", updatedAt: now - 25 * MIN,
        instructions: "Kamu bantu urus Warung Mbok Sri.\n\n- Tulis pakai bahasa sehari-hari, jangan kaku.\n- Harga selalu dalam rupiah, tanpa desimal.\n- Jangan janjikan promo yang belum disetujui.",
        loaded: true, notes: ["Prices are always shown in rupiah, no decimals.", "The menu page must stay readable on a small phone.", "Sales recap runs every two weeks."].join("\n"),
        files: [{ name: "daftar-harga.csv", bytes: 1840, status: "indexed" }, { name: "nota-dua-minggu.csv", bytes: 48210, status: "indexed" }, { name: "foto-warung.jpg", bytes: 2411000, status: "listed" }],
      },
      {
        id: "paper", name: "Paper semester ini", about: "Baca, kerangka, dan draf", model: "kimi-k3", updatedAt: now - 1.2 * DAY,
        instructions: "Kamu teman nulis paper.\n\n- Tunjuk bagian yang klaimnya lebih besar dari buktinya.\n- Jangan pernah mengarang sitasi. Kalau belum ada sumbernya, bilang belum ada.",
        loaded: true, notes: ["Draft is in English, discussion in Indonesian.", "Method chapter comes first, introduction last."].join("\n"),
        files: [{ name: "catatan-bacaan.md", bytes: 18200, status: "indexed" }, { name: "template-jurnal.pdf", bytes: 392000, status: "indexed" }],
      },
      {
        id: "korea", name: "Belajar bahasa Korea", about: "Kosakata harian dan latihan ngobrol", model: "deepseek-v4-flash", updatedAt: now - 3 * DAY,
        instructions: "Ajari bahasa Korea lewat situasi sehari-hari. Selalu kasih hangul, cara baca, dan artinya.",
        loaded: true, notes: ["Practises 10 minutes a day, mostly at night."].join("\n"),
        files: [{ name: "kosakata-minggu-1.md", bytes: 2900, status: "indexed" }],
      },
    ],
    artifacts: [
      {
        id: "menu-warung", projectId: "warung", chatId: "c-menu", name: "Menu Warung Mbok Sri", kind: "Aplikasi kecil", updatedAt: now - 25 * MIN,
        versions: [
          { n: 1, at: now - 60 * MIN, by: "agent", note: "Halaman menu", pages: [{ path: "index.html", title: "Menu", html: menu.replace('<a href="rekap.html">Lihat rekap</a>', "<span>Pesananmu</span>") }] },
          { n: 2, at: now - 25 * MIN, by: "agent", note: "Tambah halaman rekap", pages: [{ path: "index.html", title: "Menu", html: menu }, { path: "rekap.html", title: "Rekap jualan", html: recap }] },
        ],
        sources: { file: "data/nota-dua-minggu.csv", rows: 794, figures: [{ name: "Total jualan", result: "Rp 6.348.000", how: "SELECT SUM(total) FROM nota" }, { name: "Rata-rata per nota", result: "Rp 20.346", how: "Total jualan ÷ jumlah nota\n= 6.348.000 ÷ 312\n= 20.346,2" }] },
      },
      { id: "kerangka-metode", projectId: "paper", chatId: "c-paper", name: "Kerangka bab metode", kind: "Dokumen", updatedAt: now - 1.2 * DAY, versions: [{ n: 1, at: now - 1.2 * DAY, by: "agent", note: "Kerangka pertama", pages: [{ path: "index.html", title: "Kerangka", html: outline }] }] },
      { id: "kartu-hangul", projectId: "korea", chatId: "c-korea", name: "Kartu hafalan hangul", kind: "Permainan", updatedAt: now - 3 * DAY, versions: [{ n: 1, at: now - 3 * DAY, by: "agent", note: "Enam kartu pertama", pages: [{ path: "index.html", title: "Kartu", html: hangul }] }] },
      { id: "anggaran", projectId: null, chatId: "c-anggaran", name: "Anggaran bulanan", kind: "Kalkulator", updatedAt: now - 5 * DAY, versions: [{ n: 1, at: now - 5 * DAY, by: "agent", note: "Versi pertama", pages: [{ path: "index.html", title: "Anggaran", html: budget }] }] },
    ],
    chats: [
      {
        id: "c-menu", projectId: "warung", title: "Menu yang bisa dipesan dari HP", updatedAt: now - 25 * MIN, pinned: true, model: "deepseek-v4-pro", effort: "medium", loaded: true, activeArtifact: "menu-warung",
        turns: [
          turn(61 * MIN, 52_000, {
            prompt: "Bikinin halaman menu dari daftar harga, yang bisa ngitung total pesanan.",
            steps: [
              { id: "s1", kind: "read", text: "Baca daftar-harga.csv", detail: "5 menu, 2 kategori", state: "ok", ms: 800 },
              { id: "s2", kind: "think", text: "Susun menu: makan dulu, baru minum", state: "ok", ms: 6200 },
              { id: "s3", kind: "write", text: "Tulis index.html", detail: "2,8 KB", state: "ok", ms: 38_000 },
              { id: "s4", kind: "run", text: "Cek halamannya", detail: "nouride artifact check artifacts/menu-warung/index.html\nTidak ada masalah", state: "ok", ms: 1400 },
            ],
            reply: "Menunya jadi. Ketuk **+** di tiap menu, totalnya langsung kehitung di bawah.\n\nUrutannya makan dulu baru minum, ikut daftar hargamu.",
            artifacts: [{ id: "menu-warung", version: 1 }],
          }),
          turn(26 * MIN, 41_000, {
            prompt: "Tambahin rekap jualan dua minggu terakhir dong, dari nota yang aku upload.",
            steps: [
              { id: "s1", kind: "read", text: "Baca nota-dua-minggu.csv", detail: "794 baris, 312 nota", state: "ok", ms: 900 },
              { id: "s2", kind: "run", text: "Jumlahkan per menu", detail: "SELECT item, SUM(total) FROM nota GROUP BY item", state: "ok", ms: 1200 },
              { id: "s3", kind: "write", text: "Tulis rekap.html", detail: "1,7 KB, ditautkan dari halaman menu", state: "ok", ms: 27_000 },
            ],
            reply: "Rekapnya ada di halaman kedua, tautannya di kiri bawah menu.\n\n- **Total jualan:** Rp 6.348.000 dari 312 nota\n- **Paling laku:** nasi rames, Rp 2.220.000\n- **Paling sepi:** wedang jahe, Rp 406.000\n\nAngkanya bisa dicek di **Sumber**, lengkap dengan cara ngitungnya.",
            artifacts: [{ id: "menu-warung", version: 2 }],
          }),
        ],
      },
      {
        id: "c-promo", projectId: "warung", title: "Kalimat promosi buat status WA", updatedAt: now - 9 * HOUR, model: "deepseek-v4-flash", effort: "low", loaded: true,
        turns: [turn(9 * HOUR, 7000, { model: "deepseek-v4-flash", prompt: "Bikinin 3 kalimat status WA buat soto ayam, jangan lebay.", reply: "1. Soto ayam udah mateng dari jam 7. Kuahnya bening, kenyangnya awet.\n2. Hujan gini paling pas soto anget. Masih ada, mampir ya.\n3. Soto ayam 17 ribu, senyumnya gratis." })],
      },
      {
        id: "c-paper", projectId: "paper", title: "Kerangka bab metode", updatedAt: now - 1.2 * DAY, model: "kimi-k3", effort: "high", loaded: true, activeArtifact: "kerangka-metode",
        turns: [turn(1.2 * DAY, 64_000, { model: "kimi-k3", prompt: "Dari catatan bacaanku, susun kerangka bab metode.", steps: [{ id: "s1", kind: "search", text: "Cari di file proyek", detail: "catatan-bacaan.md, 4 bagian cocok", state: "ok", ms: 700 }, { id: "s2", kind: "write", text: "Tulis kerangkanya", detail: "1,3 KB", state: "ok", ms: 48_000 }], reply: "Kerangkanya empat bagian: data, pembanding, cara mengukur, dan batasan.\n\nAda dua yang masih kosong: jumlah sampel akhir dan metrik utamanya. Aku tandai di dokumennya, bukan aku karang.", artifacts: [{ id: "kerangka-metode", version: 1 }] })],
      },
      {
        id: "c-korea", projectId: "korea", title: "Kartu hafalan buat di bus", updatedAt: now - 3 * DAY, model: "deepseek-v4-flash", effort: "medium", loaded: true, activeArtifact: "kartu-hangul",
        turns: [turn(3 * DAY, 30_000, { model: "deepseek-v4-flash", prompt: "Bikin kartu hafalan dari kosakata minggu 1.", steps: [{ id: "s1", kind: "write", text: "Tulis index.html", detail: "1,9 KB", state: "ok", ms: 22_000 }], reply: "Jadi, enam kartu dulu. Yang belum hafal bakal muncul lagi di belakang.", artifacts: [{ id: "kartu-hangul", version: 1 }] })],
      },
      {
        id: "c-anggaran", projectId: null, title: "Atur uang bulanan", updatedAt: now - 5 * DAY, model: "deepseek-v4-pro", effort: "medium", loaded: true, activeArtifact: "anggaran",
        turns: [turn(5 * DAY, 33_000, { prompt: "Bikin kalkulator anggaran bulanan dalam won, yang bisa digeser-geser.", steps: [{ id: "s1", kind: "write", text: "Tulis index.html", detail: "1,8 KB", state: "ok", ms: 26_000 }], reply: "Geser angkanya, sisa tabungannya ikut berubah. Kalau minus, tulisannya bakal ngasih tahu.", artifacts: [{ id: "anggaran", version: 1 }] })],
      },
      {
        id: "c-vps", projectId: null, title: "Beda RAM dan swap", updatedAt: now - 8 * DAY, model: "deepseek-v4-flash", effort: "low", loaded: true,
        turns: [turn(8 * DAY, 6000, { model: "deepseek-v4-flash", prompt: "Jelasin beda RAM sama swap pakai analogi.", reply: "RAM itu meja kerja, swap itu lemari di pojok kamar.\n\nBarang di meja langsung keambil. Begitu mejanya penuh, sebagian dipindah ke lemari. Masih kesimpan, tapi tiap butuh kamu harus jalan dulu. Makanya server yang sering pakai swap kerasa lemot." })],
      },
    ],
  };
}
