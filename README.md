# P.A.I.M.O.N.

Personal Assistant with Intelligent Memory and Orchestrated Networks

Muka pribadi buat [Nouride](https://github.com/nouverse/nouride) di VPS sendiri: obrolan, proyek, dan artifacts, dalam app Android native dan web yang ringan. Nouride tidak diubah.

Yang di repo ini baru dites ke server tiruan. Belum ada yang tersambung ke VPS.

## Isinya

- `android/`: app Android. `core/` Kotlin murni (masuk, aliran, aturan kejadian, proyek, dan server tiruan), `app/` layarnya dengan Jetpack Compose.
- `web/`: web dengan Preact, hasilnya file statis.
- `vps/`: setelan file server dan tunnel buat web-nya, tanpa rahasia.
- `bersama/`: yang dipakai keduanya. `warna.json` warna, `kasus/` contoh kejadian Nouride dan hasil yang benar, `bingkai/bingkai.html` satu-satunya halaman yang menampung artifact di app.

App ini selalu ditulis PAIMON. Agent utama di Nouride disebut "agent utama", supaya keduanya tidak tertukar.

## Memasang app di HP

Buka tab **Actions**, pilih jalan **Android** terbaru yang hijau, lalu unduh `paimon-….apk` di bagian Artifacts. Android bakal minta izin memasang app dari browser.

Tanpa kunci tetap, tiap rakitan ditandatangani kunci debug baru, jadi versi lama harus dihapus dulu sebelum memasang yang baru. Supaya bisa ditimpa, isi secret repo `PAIMON_KEYSTORE_B64`, `PAIMON_KEYSTORE_PASSWORD`, dan `PAIMON_KEY_ALIAS`. Kunci dan token tidak pernah masuk repo.

"Serambi Coba" punya id lain, jadi tidak tertimpa. Hapus sendiri kalau sudah tidak dipakai.

## Mengembangkan

```bash
cd android && ./gradlew :core:test :app:assembleDebug   # butuh JDK 21 dan Android SDK
cd web && npm ci && npm test && npm run build:nouride
node bersama/periksa.mjs                                # warna web dan app sama
```

Tes layar di emulator (`LayarTes.kt`) jalan kalau pesan commit memuat `[layar]`, atau dari tombol **Run workflow**. Repo privat punya jatah menit Actions, jadi tidak dijalankan tiap commit.

## Lisensi pihak lain

Plus Jakarta Sans (OFL, lihat `android/lisensi/`), ikon Lucide (ISC), Preact dan marked (MIT), DOMPurify (MPL-2.0/Apache-2.0), OkHttp, Kotlin, dan AndroidX (Apache-2.0). Tidak ada kode Nouride yang disalin ke sini. Nama dan lambangnya tidak berhubungan dengan tokoh game mana pun.
