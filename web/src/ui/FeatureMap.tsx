import type { Engine } from "../engine/types";

type Status = "ada" | "rakit" | "belum";
const WORD: Record<Status, string> = { ada: "Tinggal disambung", rakit: "Perlu dirakit", belum: "Perlu dibikin" };
const MAP: [string, [string, Status, string][]][] = [
  ["Artifacts", [
    ["Panel di samping, banyak halaman, tetap interaktif", "ada", "Nouride ngirim alamat halaman yang aman buat dibingkai."],
    ["Ubah tulisan langsung di halamannya", "ada", "Perubahanmu dicatat, dan agent disuruh baca sebelum nulis ulang."],
    ["Tunjuk bagian, lalu minta diubah", "rakit", "Tampilan ini yang nyusun pesannya. Caranya bisa nyontek dashboard."],
    ["Sumber angka", "ada", "Data dan cara ngitungnya ikut di folder artifact."],
    ["Bagikan lewat tautan", "ada", "1, 7, atau 14 hari, bisa pakai kata sandi. VPS-nya perlu alamat publik."],
    ["Galeri semua artifact", "rakit", "Daftarnya cuma ada per agent, jadi digabung di sini."],
    ["Riwayat versi", "belum", "Nouride cuma nyimpan versi terakhir. Perlu penyimpan salinan kecil di VPS."],
  ]],
  ["Proyek", [
    ["Proyek dengan instruksi sendiri", "rakit", "Satu proyek jadi satu agent. Bikinnya satu tombol, di belakangnya dua langkah."],
    ["File proyek", "rakit", "Satu koleksi pengetahuan yang cuma dibaca agent proyek itu."],
    ["Catatan proyek", "ada", "Tiap agent punya catatannya sendiri."],
    ["Ingatan obrolan terpisah per proyek", "belum", "Ingatan Nouride ngikut orangnya, bukan proyeknya."],
    ["Pindahin obrolan ke proyek lain", "belum", "Obrolan nempel ke agent yang mulai."],
  ]],
  ["Obrolan", [
    ["Jawaban mengalir, langkah kerja, berhenti", "ada", "Semua lewat satu aliran kejadian."],
    ["Nyela selagi dia kerja", "ada", "Pesan susulan dibaca sebelum langkah berikutnya."],
    ["Izin dan pertanyaan berpilihan", "ada", "Tiga jawaban izin yang sama kayak di dashboard."],
    ["Model dan kedalaman per obrolan", "ada", "Pilihannya cuma berlaku di obrolan itu."],
    ["Cari dan hapus obrolan", "ada", "Judulnya dibikin otomatis, belum bisa diganti sendiri."],
    ["Riwayat yang nggak hilang", "ada", "Bawaannya obrolan diam dihapus setelah 30 hari. Tinggal ubah satu setelan."],
    ["Sematkan obrolan", "rakit", "Disimpan di browser, jadi laptop dan HP beda daftar."],
  ]],
  ["Di HP", [
    ["Dipasang di layar utama", "rakit", "Butuh HTTPS dan berkas aplikasinya. Prototipe ini belum bisa dipasang."],
    ["Input suara", "rakit", "Tombol rekamnya dibikin di sini, transkripnya dikerjain Nouride."],
    ["Notifikasi", "belum", "Sementara lewat Telegram dulu."],
  ]],
];

export function FeatureMap({ engine }: { engine: Engine }) {
  const all = MAP.flatMap(([, r]) => r), count = (s: Status) => all.filter((r) => r[1] === s).length;
  return (
    <div className="page map"><h1>Apa yang sudah bisa disambung</h1>
      <p className="lead">Semua isi prototipe ini contoh. Jawaban, langkah kerja, dan izinnya pura-pura, tapi panel artifact, ubah tulisan, dan proyeknya beneran jalan di browser kamu.</p>
      <div className="meter" role="img" aria-label={`${count("ada")} tinggal disambung, ${count("rakit")} perlu dirakit, ${count("belum")} perlu dibikin`}>{(["ada", "rakit", "belum"] as const).map((s) => <div key={s} className={s} style={{ flexGrow: count(s) }}><b>{count(s)}</b><span>{WORD[s]}</span></div>)}</div>
      {MAP.map(([title, rows]) => <section key={title}><h2>{title}</h2><ul>{rows.map(([name, s, why]) => <li key={name}><div><b>{name}</b><p>{why}</p></div><span className={`state ${s}`}>{WORD[s]}</span></li>)}</ul></section>)}
      <p className="fine">Dibaca dari kode Nouride di GitHub, 23 Desember 2026. Belum dicoba di VPS kamu.</p>
      <button type="button" className="chip" onClick={() => { engine.reset(); location.hash = ""; }}>Balikin semua data contoh</button></div>
  );
}
