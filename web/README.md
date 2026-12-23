# PAIMON

Muka pribadi buat Nouride: obrolan, proyek, dan artifacts dalam satu web ringan. App Android-nya ada di `../android`.
Belum ada yang tersambung ke VPS. Sambungannya baru dites ke Nouride tiruan.

```bash
npm install
npm run dev              # prototipe dengan data contoh
npm run build:nouride    # web sungguhan, hasilnya di dist-nouride/, gagal kalau JavaScript-nya lewat 80 kB
npm test                 # aturan kejadian dan aliran, tanpa browser; kasusnya dari ../bersama/kasus
npm run fake             # Nouride tiruan di http://localhost:4180/paimon/ (GERBANG=1 menambah tiruan Cloudflare Access)
node test/e2e/jalan.mjs  # web sungguhan di Chromium, ke Nouride tiruan di balik Access tiruan
```

Tes di browser butuh `npm install` di `test/e2e` (puppeteer-core dan @sparticuz/chromium).

## Isinya

- `src/engine/types.ts`: kontrak antara tampilan dan mesin. Tiap fungsi menyebut rute Nouride yang mengisinya.
- `src/engine/nouride.ts`, `stream.ts`, `reduce.ts`: mesin asli, aliran kejadian, dan aturan merangkainya.
- `src/engine/mock.ts` dan `seed.ts`: mesin tiruan dan data contoh buat prototipe.
- `src/ui/`: tampilannya, ditulis dengan Preact.
- `docs/RENCANA-SAMBUNGAN.md`: rencana awal. Yang berlaku sekarang TSD PAIMON.

Nama, lambang, dan pola tegelnya dibuat khusus. Font Plus Jakarta Sans (OFL), ikon Lucide (ISC), Preact dan marked MIT, DOMPurify MPL-2.0/Apache-2.0.
Tidak ada kode Nouride yang disalin ke sini.
