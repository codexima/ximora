# AGENTS.md

## What this repo is
Ximora: a front end that people host themselves for [Nouride](https://github.com/nouverse/nouride), with chats, projects and artifacts. A native Android app, a light web client, and later one small backend on the same VPS. Nouride is never modified.

- One repo with a firm line between two clients, one backend and the contract they share. Read `docs/modules.md` before writing code.
- One branch per line of `docs/features.md`. Each branch has its own agent and ends in a pull request to `dev`. **The owner alone changes `dev` and `main`.** Read `docs/git.md` before any git command.
- Nothing here has met a real Nouride yet. "Works" means: against the practice servers. `docs/agent-setup.md` has a table of what is known to differ, "Known differences from the real Nouride". Ids like C2, H3 or M1 on a feature line are its rows.

## Which document decides
1. `docs/prd.md` says **what** to build. Ids look like F16.
2. `docs/tsd.md` says **how**. Refer to it by heading.
3. When they disagree, the PRD wins. Quote both and tell the owner.
4. `docs/modules.md` adds three things the TSD doesn't have. They are listed there.

Both are copies from 28 December 2026 and read-only here. They aren't in the public repo: git ignores them, and each worktree gets a copy. If they are missing, stop and tell the owner. Never commit them, and don't copy the server's layout or the phone's model out of them. Read only the parts your line names, because they are long. Wireframes and demos made before that date show old screens: the section "Simpler screens" in the PRD wins.

## Commands
Run from the repo's root unless it says otherwise. All were run on the owner's machine (WSL2), except where it says so.

An agent's shell there finds neither Node nor the Android SDK, and `java` is Java 25 without a compiler, which Gradle refuses. Start a command with:

```bash
export PATH="$HOME/.nvm/versions/node/v22.24.0/bin:$PATH" ANDROID_HOME="$HOME/Android/Sdk" JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
```

- Contract: `node shared/check.mjs` · after a change in `shared/draw.mjs`: `node shared/draw.mjs`
- Web, in `web/`: `npm ci` · `npm test` · `npm run build:nouride` (fails above 80 kB of JavaScript) · `npm run dev` for the prototype
- Practice Nouride with the real client, in `web/`: `PORT=4109 npm run fake`, then open `/sign-in`. `GATE=1` puts a practice Access in front, on the next port
- Browser scenarios, in `web/`, after `npm run build:nouride`: `npm ci` in `test/e2e` once, then `node test/e2e/run.mjs` and `node test/e2e/brand.mjs`. They bring their own Chromium, for 64-bit Linux only
- Android, in `android/`: `./gradlew :core:test :app:assembleXimoraDebug :app:lintXimoraDebug` · one test: `./gradlew :core:test --tests '*ReducerTest*'`
- Screens on an emulator: not possible on this machine, it has no `/dev/kvm`. GitHub runs them for a pull request whose newest commit message contains `[screens]`, or from **Run workflow** on the Checks workflow. Where there is an emulator, in `android/`: `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedXimoraDebugAndroidTest`
- APK for the owner's phone, in `android/`: `./gradlew :app:assemblePaimonDebug`. It ends up in `app/build/outputs/apk/paimon/debug/`. Its version is `0.2.<number of commits, merge commits left out>`, so a shallow clone can't build
- Backend: nothing yet. `base/backend` creates it and adds its commands here
- Boundaries: `python3 tools/check_boundaries.py --base origin/dev`
- What can start now: `python3 tools/next_branches.py --fetch`
- CI: `.github/workflows/checks.yml` runs these checks on every pull request to `dev` and `main`, and `all-checks` sums them up. `packages.yml` builds the APKs and the web package

## Where things are
| Path | Side | Holds |
| --- | --- | --- |
| `shared/`, `brands/` | Contract | Event cases, route samples, words, colors, drawings, the artifact frame, one folder per copy of the app |
| `web/src/engine/` | Web | The only code that knows addresses, sign-in and event rules |
| `web/src/ui/` | Web | Screens. They read the state and call the engine |
| `android/core/` | Android | Plain Kotlin: calls, event rules, state, the practice server |
| `android/app/` | Android | Compose screens and everything of Android |
| `backend/`, `vps/` | Backend | The thin backend, and example settings without secrets |

## Rules for both clients
- What Nouride does was read from version 0.8.73. Follow the TSD and don't guess a route. If the source has to be read again, use its public repo and name the file.
- Unknown fields are ignored, and missing ones get a safe value.
- A changed event rule gets a case in `shared/cases/` first. It must pass in TypeScript and in Kotlin.
- **As simple as a chat app.** No screen asks for an agent, a model or a permission for commands. Status shows only when something is wrong. A setting that belongs to Nouride stays in its dashboard.
- Every text on the screen is English in the code and has its Indonesian in `shared/words/id.json`. No text gives the agent a character or a greeting: that comes from the agent.
- No brand in code. The name, logo and colors come from `brand.json`. PAIMON appears only in `brands/paimon/`, `shared/draw.mjs`, tests and documents.
- WCAG 2.2 AA (TSD, Accessibility in both clients). Touch targets at least 48 dp on Android and 44 px on the web. Text contrast at least 4.5 to 1.
- Artifacts are pages made by an agent, so treat them as hostile. They run only in the frame of `shared/frame/frame.html`, without the app's cookies, tokens or channel.
- An approval shows the whole request before a button works: every path, every value, and a mark when Nouride cut something off. No client answers one by itself.

## Web and Android
- Web: Preact, no state library, at most 80 kB of JavaScript for the first page. No CDN. Chromium browsers are supported.
- Android: Compose, minimum Android 10. No dependency injection library, no `EncryptedSharedPreferences`, plain HTTP refused.

## Backend
- One Bun service with built-in SQLite, at most 100 MB of memory. It stores only what Nouride doesn't have, and never chat text.
- It uses the owner's own session. It never answers an approval, and never repeats a failed answer.
- Streams pass through byte for byte, with Bun's idle limit switched off for them.
- Every write can be repeated safely, because the client makes the id. Database steps only go forward.
- Logs: route name, status, duration, size. Never a cookie, token, query, title or chat text.

## Tests
- Every branch ships its tests. A bug fix starts with a test that fails.
- Never skip, loosen or delete a test to get green. If a test is wrong, say so and stop.
- A practice server only imitates. Never bend it to what a client expects: it follows Nouride's source, and the table in `docs/agent-setup.md`. What was never tried on the real Nouride goes under "Not tested" in the pull request.

## Never
- Never connect to the owner's VPS, Nouride, Cloudflare, Firebase or phone. The owner does that, and `docs/features.md` lists it as gates.
- Never ask for, print or commit a token, key, keystore or `.env`. Example values are invented.
- Never write the owner's name, hostnames, agent names or install details into code, tests, documents or commits. This repo is public.
- Never copy code from Nouride, and never from files in happy that follow Telegram's GPL code. Other borrowed code needs its license notice (TSD, Ideas from other projects).
- Never copy the name, logo or artwork of Claude, Anthropic or a game character.
- Never commit on, push to or merge into `main` or `dev`, never merge a pull request, never force-push, never rewrite old commits.
- Ask before: a new dependency, a change to a merged database step, a change in `shared/` that breaks a side, a new Android permission.

## Done means
- [ ] Every "Accepted when" of the line's PRD ids is met, or named as another branch's work or a gate
- [ ] The checks of every side that changed pass, and so do `node shared/check.mjs` and `tools/check_boundaries.py`. The output was shown
- [ ] `risk-reviewer`, `screen-checker` and `scope-checker` have no open High finding
- [ ] The feature's line in `docs/features.md` is ticked in the last commit
- [ ] The branch has the latest `origin/dev`, and the checks ran after that
- [ ] The pull request to `dev` is open, with the template filled in
