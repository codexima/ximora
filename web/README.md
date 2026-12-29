# Ximora web

A front end for a self-hosted Nouride: chats, projects and artifacts in one lightweight web client. The Android app is in `../android`.
Nothing has been connected to a real Nouride yet. The connection has only been tested against a fake Nouride.

```bash
npm ci
npm run dev              # prototype with sample data
npm run build:nouride    # the real client, written to dist-nouride/; fails if its JavaScript exceeds 80 kB
npm test                 # event reducer and stream, without a browser; cases come from ../shared/cases
npm run fake             # fake Nouride: open http://localhost:4180/sign-in (GATE=1 adds a fake Cloudflare Access, which also uses the next port)
node test/e2e/run.mjs    # the real client in Chromium, against the fake Nouride behind the fake Access
node test/e2e/brand.mjs  # one build under three names
```

The browser tests need `npm ci` in `test/e2e` (puppeteer-core and @sparticuz/chromium, at fixed versions) and a web build. They run on 64-bit Linux only. GitHub runs them on every pull request that touches the web client.

## What's inside

- `src/engine/types.ts`: the contract between the interface and the engine. Each function names the Nouride route behind it.
- `src/engine/nouride.ts`, `stream.ts`, `reduce.ts`: the real engine, the event stream, and the rules that assemble it.
- `src/engine/mock.ts` and `seed.ts`: the mock engine and sample data for the prototype.
- `src/ui/`: the interface, written with Preact.
- `src/words.ts`: the interface's words in Indonesian and English, from `../shared/words`. The prototype's sample data and its feature map are in Indonesian only.
- `src/brand.ts`: the name, logo, mascot and colors, read from `brand.json` when the page opens. See `../brands/README.md`.

The marks, the tiles and the mascot are original. Plus Jakarta Sans (OFL), Lucide icons (ISC), Preact and marked (MIT), DOMPurify (MPL-2.0/Apache-2.0).
No Nouride code is copied here.
