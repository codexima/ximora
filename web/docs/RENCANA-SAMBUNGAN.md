# Rencana sambungan ke Nouride

> Digantikan TSD PAIMON (Claude Doc, 23 Desember 2026): Android native dan web Preact. Berkas ini tinggal catatan rute.

Dibaca dari repo nouverse/nouride, commit 99aca87 (0.8.71), 23 Desember 2026. Belum ada yang dicoba di VPS.
Semua rute di bawah `/api/control` kecuali disebut lain.

## Keputusan teknis

**Tampilan sendiri, tanpa assistant-ui.** Pustaka itu enak buat daftar pesan, tapi contoh ala Claude-nya tidak mencakup sidebar dan artifacts, dan proyek harus dibikin sendiri juga. Nouride mengirim turn dengan langkah, izin, dan pesan susulan, bukan token chat biasa, jadi tetap perlu penerjemah. Versinya juga masih 0.x dan sering rilis.

**Bukan mengubah dashboard bawaan.** Panel artifact di sana sudah matang dan boleh ditiru buat pemakaian sendiri (FSL-1.1-ALv2), tapi salinannya harus digabung ulang tiap Nouride rilis. Kalau dipakai, salinannya tidak boleh bernama Nouride.

## Alamat

Nouride menolak kiriman dari asal yang berbeda (`Sec-Fetch-Site` harus `same-origin`), dan bingkai artifact cuma boleh dibuka dari asal yang sama. Jadi satu host:

| Alamat | Ke |
|---|---|
| `/paimon/*` | file statis dari `dist/` |
| selebihnya (`/api`, `/artifact`, `/dashboard`, `/s/artifacts`) | Nouride di `127.0.0.1:18254` |

Pilihan: Tailscale Serve (HTTPS otomatis, cuma bisa dibuka dari perangkat sendiri) atau Caddy. Yang belum dicek: apakah Tailscale Serve meneruskan host aslinya dengan benar untuk dua jalur sekaligus. Nouride tetap di loopback.

Login memakai sesi dashboard yang sudah ada (cookie HttpOnly, `Path=/`), jadi PAIMON tidak pernah memegang kata sandi. Kalau `GET /auth/me` menolak, arahkan ke `/dashboard/login`. Konsekuensinya, kode di `/paimon/` punya kuasa yang sama dengan dashboard: jangan taruh skrip pihak ketiga di sana.

## Proyek = satu agent + satu koleksi pengetahuan

| Di PAIMON | Di Nouride |
|---|---|
| Bikin proyek | `POST /setup/agent` (akun admin), lalu `POST /knowledge` dengan `agents: [id]` |
| Instruksi | `POST /agents/:id/files/SOUL.md` |
| File | `POST /knowledge/:id/documents`, dicari lewat alat `memory`, bukan dibaca utuh tiap kali |
| Catatan agent | `GET/POST /agents/:id/files/MEMORY.md` |
| Obrolan proyek | `GET /sessions?agent=:id` |
| Artifacts proyek | folder `artifacts/` milik agent itu |

Yang tidak cocok dengan pemetaan ini:

- **Ingatan obrolan tidak terpisah.** Di chat pribadi, agent mana pun mengingat obrolan orang yang sama. Mematikan `recall` berlaku untuk orangnya, bukan per agent. Pemisahan betulan berarti mengubah Nouride.
- **Obrolan tidak bisa pindah proyek**, karena sesi menempel ke agent-nya.
- Agent baru dibuat dengan izin menjalankan perintah kecuali `allow_exec: false`. PAIMON sebaiknya mengirim `false` dan `auto_on: false` secara bawaan.

## Artifacts

| Di PAIMON | Di Nouride |
|---|---|
| Tampil di panel | `POST /artifacts/view`, alamatnya dipasang di iframe |
| Ubah tulisan | `POST /artifacts/edit-view`, lalu `POST /artifacts/edit` |
| Markdown dan CSV | `GET/POST /artifacts/text` |
| Artifact aktif dan daftar milik agent | `GET/PUT /sessions/:id/artifact` |
| Gambar kartu | `GET /artifacts/picture` |
| Sumber | `GET /artifacts/sources`, `/artifacts/sources/rows` |
| Bagikan | `GET/POST /artifacts/shares`, `/artifacts/shares/revoke`, perlu `public_url` |

- **Galeri** digabung dari daftar per agent, lewat satu sesi milik masing-masing agent.
- **Riwayat versi** belum ada. Rencana: layanan kecil di VPS yang menyalin folder artifact tiap langkah `write` selesai. Nouride meminta agent menyimpan salinan di folder kerjanya, tapi tidak ada rute untuk membacanya.
- Selama halaman ditulis, stream cuma memberi ukuran (`generating · 4.1 KB`), bukan isinya. Jadi halaman muncul setelah selesai, tidak menetes baris per baris.

## Obrolan

`POST /chat/upload` → `POST /chat/send` → `GET /events/stream?frames=1&chat=&gateway=`. Riwayat dari `GET /sessions/:id/turns`. Berhenti lewat `POST /stop`, izin lewat `POST /approvals/:id/{allow-once,allow-always,deny}`, model lewat `GET/POST /chat/choices` dan `GET /chat/models`.

- Jawaban disusun dengan `text.slice(0, from) + text`, bukan ditempel di belakang.
- Abaikan jenis kejadian yang tidak dikenal, dan cek versi mayor protokolnya (sekarang 1.x).
- `[retention] session_days` bawaannya 30: obrolan yang diam 30 hari dihapus beserta filenya. Isi `0` supaya disimpan terus.
- Ganti judul obrolan pribadi dan sematan belum ada rutenya. Sematan disimpan di browser.
- Suara: rekam di browser (butuh HTTPS), unggah sebagai audio. Transkrip jalan kalau `[media] transcribe_provider` diisi.

## Urutan kerja

1. `src/engine/nouride.ts` untuk obrolan: masuk, daftar, kirim, stream, berhenti, izin, model.
2. Panel artifact asli: tampil, ubah, tunjuk, sumber, bagikan.
3. Proyek: bikin agent dan koleksinya, instruksi, file, catatan.
4. Pasang di HP: manifest, ikon, service worker, lalu rekam suara.
5. Penyimpan versi artifact.

Langkah 1 menyentuh VPS, jadi menunggu persetujuan Aan.
