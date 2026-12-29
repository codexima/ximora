# Ximora

A front end you host yourself for [Nouride](https://github.com/nouverse/nouride): chats, projects and artifacts, in a native Android app and a lightweight web client. Nouride itself is not modified.

You choose what your copy is called. The name, logo, mascot and colors are settings: see [Your own name and logo](#your-own-name-and-logo).

Everything here has only been tested against a fake server. Nothing has been connected to a real Nouride yet.

## What's inside

- `android/`: the Android app. `core/` is plain Kotlin (sign-in, event stream, event reducer, projects and the fake server), `app/` holds the Jetpack Compose screens.
- `web/`: the web client, built with Preact into static files.
- `brands/`: one folder per copy of the app. `ximora/` is the default.
- `vps/`: example settings for the file server and the tunnel, without secrets.
- `shared/`: what both clients use. `colors.json` is the default palette, `draw.mjs` holds every drawing, `words/` holds the translations, `cases/` holds sample Nouride events with their expected results, and `frame/frame.html` is the only page that hosts artifacts inside the app.

The interface speaks Indonesian and English, and can follow the phone or the browser: the button with the two letters switches it at once. See [Languages](#languages). Nouride's main agent is always shown as "the main agent", never by its own name, so the app and the agent don't get mixed up.

## Your own name and logo

Make a folder in `brands/` with one file, `files/brand.json`. A name and an Android application id are enough:

```json
{
  "name": "Rumah",
  "android": { "applicationId": "com.example.rumah" }
}
```

Without a logo, the app shows the first letter of the name. [brands/README.md](brands/README.md) lists everything else: logo, mascot, colors, tiles and the launcher icon.

**Web:** put the contents of your `files/` folder next to `index.html` on the server, over the default ones. That is all: the page reads them each time it opens, so nothing is built again.

**Android:** the name under the icon, the icon and the application id are fixed when the app is built, so you build your own:

```bash
cd android && ./gradlew :app:assembleRumahDebug   # the folder name, with a capital letter
```

The name shown inside the app follows the web client's `brand.json` once the server has answered.

`node shared/check.mjs` tells you when a file is missing, or when text in your colors would be hard to read.

`brands/paimon/` is a real second copy, and a good example to start from. PAIMON stands for Personal Assistant with Integrated Memory and Orchestrated Agents. Please use your own name and drawings for yours.

## Which agents show

Nouride may run agents that have nothing to do with this app. Without any setting, both clients show only the main agent and the projects made in the app. To show another agent as a project too, add its id to the `brand.json` on the server:

```json
{
  "name": "Rumah",
  "agents": ["librarian", "gardener"],
  "android": { "applicationId": "com.example.rumah" }
}
```

The ids are in the Nouride dashboard. The web client reads the file each time the page opens, and the app each time it refreshes its lists, so nothing is built again and both show the same. Until the app can connect to a real server, it only sees its practice server.

- **Projects made here** get an id that starts with `ximora-`. That is how both clients recognize them.
- **Chats in Telegram, Discord and WhatsApp** never show, whichever agent they belong to.
- **An approval that a hidden agent waits for** is answered in the Nouride dashboard, or in the chat it came from. Unanswered, it expires after the time set in Nouride, five minutes by default.
- **This tidies the screen, it is not a lock.** Anyone who can sign in still reaches every agent through Nouride itself.

## Languages

The English text in the code is the key, and `shared/words/id.json` holds the Indonesian one for both clients. `shared/words/one.json` holds the English singulars. `node shared/check.mjs` fails when a text on either side has no translation, or when a translation is no longer used.

A brand chooses the language it starts in with `language` in its `brand.json`. What stays as it is: what the agent writes, the names of its steps, and Nouride's own error messages. The agent answers in whatever language you write in.

To add a language: copy `id.json`, translate the right-hand side, then list it in `web/src/words.ts` and in `LanguageChoice.kt`.

## The agent's greeting

A new chat opens with the agent's own greeting, in its own words. Ximora reads it from a line in the agent's `IDENTITY.md` in Nouride, next to the name and the headline:

```md
- **Greeting:** Good to see you. What are we making today?
```

Edit that file on the agent's Files page in the Nouride dashboard, or ask the agent to propose the change, which you then approve. Each project is an agent, so each project can have its own greeting. It is shown as written, in whatever language the interface is, and cut after 120 characters. Nouride itself gives this line no special meaning. An agent without one gets a neutral "Where shall we start?", and nothing about an agent's character is written into the app.

## Installing the app on a phone

Open the **Actions** tab, pick the latest green **Packages** run, and download the APK under Artifacts: one for Ximora and one for PAIMON. That workflow runs when `main` changes, or from its **Run workflow** button on `main` or `dev`. It also packs the web client. Android will ask for permission to install apps from the browser. Two brands can be installed side by side, because their application ids differ.

Without a fixed key, every build is signed with a new debug key, so the old version has to be uninstalled first. To allow updates in place, give GitHub a fixed key. Keys and tokens never go into the repository, and these three are never repository secrets, because a workflow on any branch of the repo could read those.

1. Under **Settings**, **Environments**, make an environment called `release`.
2. Under **Deployment branches and tags**, choose **Selected branches and tags** and add the branches `main` and `dev`, nothing else.
3. Add `APP_KEYSTORE_B64`, `APP_KEYSTORE_PASSWORD` and `APP_KEY_ALIAS` as **environment secrets** of `release`.

`APP_KEYSTORE_B64` is the output of `base64 -w0 your-keystore-file`. Run it yourself and never paste the result into a chat. For the key that Gradle made on your machine, `~/.android/debug.keystore`, the password is `android` and the alias `androiddebugkey`. These are the same everywhere, so the file itself is the secret. A key of your own has its own values, and its key password must equal the keystore password.

If these three are already repository secrets, delete them there. If `release` already exists, check its branch limit before you add the secrets.

Do steps 1 and 2 before the **Packages** workflow runs for the first time. GitHub creates a missing environment by itself, without any branch limit.

The version is `0.2.<number of commits, merge commits left out>`, the same for one commit on your own machine and on GitHub, so a newer build of the same branch installs over an older one if both have the same key. Merge commits don't count, so releasing `dev` to `main` doesn't put `main` ahead. A build from `main` installs over one from `dev` only once `main` has those commits. It needs the full history: a shallow clone stops the build.

## Development

Each line runs from the repo's root. You need Node 22.17 or newer, JDK 21 and the Android SDK.

```bash
(cd android && ./gradlew :core:test :app:assembleXimoraDebug :app:lintXimoraDebug)
(cd web && npm ci && npm test && npm run build:nouride)
(cd web/test/e2e && npm ci) && (cd web && node test/e2e/run.mjs && node test/e2e/brand.mjs)   # after the web build; 64-bit Linux only
node shared/check.mjs                                         # same colors, drawings and words everywhere, and every brand complete
```

GitHub runs the same checks on every pull request to `dev` and `main`. A side that the pull request doesn't touch is skipped, and the check called `all-checks` sums them up.

The emulator tests (`ScreensTest.kt`) take the longest, so they run only when asked: put `[screens]` in the newest commit message of a pull request, or press **Run workflow** on the **Checks** workflow.

## Third-party licenses

Plus Jakarta Sans (OFL, see `android/licenses/`), Lucide icons (ISC), Preact and marked (MIT), DOMPurify (MPL-2.0/Apache-2.0), OkHttp, Kotlin and AndroidX (Apache-2.0). No Nouride code is copied here, and this project is not made or endorsed by the makers of Nouride. The marks, the tiles and Pakis, the mascot in `brands/paimon/`, are original drawings and show no game character.
