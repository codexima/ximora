# P.A.I.M.O.N.

Personal Assistant with Intelligent Memory and Orchestrated Networks

A personal front end for a self-hosted [Nouride](https://github.com/nouverse/nouride): chats, projects and artifacts, in a native Android app and a lightweight web client. Nouride itself is not modified.

Everything here has only been tested against a fake server. Nothing is connected to a VPS yet.

## What's inside

- `android/`: the Android app. `core/` is plain Kotlin (sign-in, event stream, event reducer, projects and the fake server), `app/` holds the Jetpack Compose screens.
- `web/`: the web client, built with Preact into static files.
- `vps/`: file server and tunnel settings for the web client, without secrets.
- `shared/`: what both clients use. `colors.json` is the palette, `draw.mjs` holds every drawing (the mark, the tiles, the artifact pictures and Pakis) and writes `art/shapes.json` for both clients, `cases/` holds sample Nouride events with their expected results, and `frame/frame.html` is the only page that hosts artifacts inside the app.

The interface is in Indonesian. The app is always written as PAIMON, and Nouride's main agent is shown as "agent utama", so the two don't get mixed up.

## Installing the app on a phone

Open the **Actions** tab, pick the latest green **Android** run, and download `paimon-….apk` under Artifacts. Android will ask for permission to install apps from the browser.

Without a fixed key, every build is signed with a new debug key, so the old version has to be uninstalled first. To allow updates in place, set the repository secrets `PAIMON_KEYSTORE_B64`, `PAIMON_KEYSTORE_PASSWORD` and `PAIMON_KEY_ALIAS`. Keys and tokens never go into the repository.

The earlier trial app, "Serambi Coba", has a different application id, so it stays installed next to PAIMON. Remove it by hand when you no longer need it.

## Development

```bash
cd android && ./gradlew :core:test :app:assembleDebug   # needs JDK 21 and the Android SDK
cd web && npm ci && npm test && npm run build:nouride
node shared/check.mjs                                   # web and app use the same colors and drawings
```

The emulator tests (`ScreensTest.kt`) run when a commit message contains `[screens]`, or from the **Run workflow** button. Private repositories have a monthly quota of Actions minutes, so they don't run on every commit.

## Third-party licenses

Plus Jakarta Sans (OFL, see `android/licenses/`), Lucide icons (ISC), Preact and marked (MIT), DOMPurify (MPL-2.0/Apache-2.0), OkHttp, Kotlin and AndroidX (Apache-2.0). No Nouride code is copied here. The mark, the tiles and Pakis, the mascot, are original drawings and show no game character.
