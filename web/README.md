# PAIMON web

A personal front end for Nouride: chats, projects and artifacts in one lightweight web client. The Android app is in `../android`.
Nothing is connected to a VPS yet. The connection has only been tested against a fake Nouride.

```bash
npm install
npm run dev              # prototype with sample data
npm run build:nouride    # the real client, written to dist-nouride/; fails if its JavaScript exceeds 80 kB
npm test                 # event reducer and stream, without a browser; cases come from ../shared/cases
npm run fake             # fake Nouride at http://localhost:4180/paimon/ (GERBANG=1 adds a fake Cloudflare Access)
node test/e2e/run.mjs    # the real client in Chromium, against the fake Nouride behind the fake Access
```

The browser tests need `npm install` in `test/e2e` (puppeteer-core and @sparticuz/chromium).

## What's inside

- `src/engine/types.ts`: the contract between the interface and the engine. Each function names the Nouride route behind it.
- `src/engine/nouride.ts`, `stream.ts`, `reduce.ts`: the real engine, the event stream, and the rules that assemble it.
- `src/engine/mock.ts` and `seed.ts`: the mock engine and sample data for the prototype.
- `src/ui/`: the interface, written with Preact.
- `docs/CONNECTION-PLAN.md`: the first plan, in Indonesian. The PAIMON TSD replaces it.

The name, mark and tile pattern are original. Plus Jakarta Sans (OFL), Lucide icons (ISC), Preact and marked (MIT), DOMPurify (MPL-2.0/Apache-2.0).
No Nouride code is copied here.
