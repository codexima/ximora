# Setting up Claude Code for this repo

For the owner. These files prepare the existing repo for Claude Code: rules, agents, guards and a plan of 60 branches with 8 gates. They change no app code. What still differs from the real Nouride, and which branch fixes it, is under "Known differences from the real Nouride".

## What your machine needs

Written for a 64-bit Intel or AMD Linux machine. The packages below have the right versions on Ubuntu 24.04 and newer, and on Debian 13 and newer. On another Linux, install the same versions its own way. Run everything in your own terminal, not in Claude Code.

**1. Basics and Java**

```
sudo apt update
sudo apt install git curl wget unzip python3 openjdk-21-jdk libnss3 libnspr4 libexpat1
```

The last three are what the browser for the web tests needs. That browser comes with `npm install`, so you don't need Chrome.

**2. GitHub CLI,** from GitHub's own package list, because the one in Ubuntu is old ([guide](https://github.com/cli/cli/blob/trunk/docs/install_linux.md), also for Fedora):

```
sudo mkdir -p -m 755 /etc/apt/keyrings
wget -qO- https://cli.github.com/packages/githubcli-archive-keyring.gpg | sudo tee /etc/apt/keyrings/githubcli-archive-keyring.gpg > /dev/null
sudo chmod go+r /etc/apt/keyrings/githubcli-archive-keyring.gpg
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/githubcli-archive-keyring.gpg] https://cli.github.com/packages stable main" | sudo tee /etc/apt/sources.list.d/github-cli.list > /dev/null
sudo apt update && sudo apt install gh
gh auth login
gh auth setup-git
```

**3. Node 22,** with [nvm](https://github.com/nvm-sh/nvm). Open a new terminal between the two lines:

```
curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.41.0/install.sh | bash
nvm install 22 && nvm alias default 22
```

**4. Android command line tools.** Android Studio isn't needed. On [its download page](https://developer.android.com/studio#command-line-tools-only), take the Linux file under "Command line tools only". Then, with the file's real name in the first line:

```
unzip ~/Downloads/commandlinetools-linux-*.zip -d /tmp/clt
mkdir -p ~/Android/Sdk/cmdline-tools
mv /tmp/clt/cmdline-tools ~/Android/Sdk/cmdline-tools/latest
echo 'export ANDROID_HOME="$HOME/Android/Sdk"' >> ~/.bashrc
echo 'export PATH="$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools"' >> ~/.bashrc
```

Open a new terminal, so that both lines count (with zsh, write them into `~/.zshrc`):

```
sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-37.1" "build-tools;36.0.0"
```

Google now calls `sdkmanager` deprecated in favour of its new `android` tool, without a date for its end. It is used here because GitHub's machines build this app with it. If it is gone one day: `android sdk install platform-tools platforms/android-37.1 build-tools/36.0.0`.

**5. Claude Code,** 2.1.271 or newer:

```
curl -fsSL https://claude.ai/install.sh | bash
```

**6. Your name on commits.** Agents commit with whatever is set here. The email GitHub gives you for this is under Settings, Emails:

```
git config --global user.name "Your Name"
git config --global user.email "your-github-noreply-address"
git config --global commit.gpgsign false
```

**Check everything at once:**

```
git --version; gh auth status; python3 --version; node --version; java -version; sdkmanager --version; claude --version
```

Expected: Python 3.11 or newer, Node 22.17 or newer, Java 21.

**If `java -version` shows a newer Java,** as on Ubuntu 26.04, point Gradle at 21. A newer one that is only a runtime stops the build with "does not provide the required capabilities: [JAVA_COMPILER]". Add this to `~/.bashrc`, before the APK commands and before you start Claude Code:

```
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
```

**Later:** Bun, from line 17 on. An **emulator** is optional and needs about 7 GB of disk. Without one, the screen tests run on GitHub. For one, check first that `/dev/kvm` exists, then use the commands of the step "Emulator" in the job `screens` of `.github/workflows/checks.yml`, without its line that deletes folders. Gradle alone may use 3 GB of memory, so 16 GB in the machine is a sensible minimum beside an emulator. That figure is an estimate.

**No secrets are needed to build or test.** Everything runs against practice servers.

## Put the files in

The repo already has code. Only `.gitignore` is replaced, by the same file with eight more lines.

1. Get the repo and a clean `main`. With a copy from before the repo moved, run `git remote set-url origin` with the new address first.
   ```
   gh repo clone codexima/ximora
   cd ximora
   git switch main && git pull
   ```
2. Unpack the zip and copy everything in. The `/.` at the end takes the hidden files along:
   ```
   unzip ~/Downloads/ximora-agent-setup.zip -d ~
   cp -r ~/ximora-agent-setup/. .
   git status
   git diff .gitignore
   ```
   `git status` shows only new files and `.gitignore`, and the diff only added lines. It doesn't show `docs/prd.md` and `docs/tsd.md`: see "The PRD and TSD stay on your machine" below.
3. Commit on `main`, make `dev`, and push both:
   ```
   git add -A
   git commit -m "Add the Claude Code setup"
   git switch -c dev
   git push -u origin main dev
   ```
4. On GitHub, do points 1 to 4 under "What the owner sets on GitHub" in `docs/git.md`. Point 5 comes after the first pull request.
5. Stay on `dev` and run `claude` in the folder. Accept the trust question, because the permissions and hooks only work after that. `/status` should list the project settings, and `/model` should say opusplan.
6. Try the guard once: write `Run: git commit --allow-empty -m test`. It has to be refused, with a message about `dev`. If it isn't, stop here.
7. Press Shift+Tab until plan mode is on, and paste:
   ```
   Read AGENTS.md, docs/git.md, docs/modules.md and docs/features.md.
   Plan line 1, base/project, and stop. Wait for my yes.
   After my yes, start its branch-owner and give me the pull request.
   ```

After that: review and merge the pull request, then write `Merged. Plan the next ready lines.`

## The PRD and TSD stay on your machine

The repo is public. The TSD describes your server's layout and your phone, and both link to private pages. So `.gitignore` keeps `docs/prd.md` and `docs/tsd.md` out of it, and `.worktreeinclude` copies them into every worktree, where the agents read them.

- **A new clone doesn't have them.** Keep the zip, or copy the two files by hand.
- **To publish them,** read them through first, then delete their two lines in `.gitignore`. That can't be taken back once they are pushed.

## Phase 0: what only you can do

Every line without a gate can be built meanwhile. No project code starts before G2 and G3.

| Gate | What you do |
| --- | --- |
| G1 | Follow the VPS guide: tunnel, Access, the settings of Nouride, then open the web client. Until lines 9, 57 and 58 are merged, only read and try chats there. Make no project, and answer approvals in Nouride's dashboard |
| G2 | In the Nouride dashboard, set every agent that may answer projects to "Careful: ask before anything new", and give it a purpose line. If a coding tool answers it, also set that tool to "Ask when risky". Both are needed (C1, N3). They hold for all of that agent's work, so it will ask more often |
| G3 | Run the trial script of line 4 on the VPS, read its report, decide |
| G4 | Make the signing key and back it up |
| G5 | Install the APK of line 5, enter the address and both tokens on the phone, send a message, open an artifact |

When one is passed, tell the main session: `G1 is passed.` It then opens a small pull request that ticks the gate.

## APKs for your phone

Ask the main session for one. It builds on your machine from `dev` or `main` and gives you the path of the file. You install it.

- **The key.** Gradle signs with `~/.android/debug.keystore`, which it makes at the first build and uses for every later one on this machine. So back up that file, and updates install over each other. For APKs from GitHub, put the same file in the secrets of the environment `release`, never in the repository's secrets, as the README describes. Agents can't read the file with their own tools, but Gradle does.
- **The first time,** the app from GitHub that is on the phone now has another key and has to be removed.
- **Version numbers.** An APK is `0.2.<number of commits, merge commits left out>`, built here or on GitHub, so a later one from the same branch installs over an earlier one. One from `main` installs over one from `dev` once `main` has its commits. An APK from before line 1 calls itself 0.2.1 when built here.

## The files

| File | What it does |
| --- | --- |
| `AGENTS.md` | Rules for every agent: commands, folders, limits, what "done" means |
| `CLAUDE.md` | What the main session does, and the two rules that always hold |
| `docs/git.md` | Branches, worktrees, pull requests, and what you set on GitHub |
| `docs/features.md` | 60 branches in order, with PRD ids and TSD headings, and the 8 gates |
| `docs/modules.md` | The line between the two clients, the backend and the contract |
| `docs/prd.md`, `docs/tsd.md` | Copies from 28 December 2026, read-only. They stay out of the public repo |
| `docs/agent-setup.md` | This page, with the table of known differences from the real Nouride |
| `.claude/settings.json` | Model, permissions, no co-author lines |
| `.claude/agents/` | Eight agents, listed below |
| `.claude/hooks/git_guard.py` | Keeps agents away from `main`, `dev` and the settings on GitHub |
| `.claude/hooks/only_paths.py` | Keeps each builder on its own side |
| `.github/pull_request_template.md` | What every pull request has to say |
| `.worktreeinclude` | Copies the PRD, the TSD, `.env` and `android/local.properties` into each new worktree |
| `.gitignore` | The old one, plus eight lines: Claude Code, Python, the PRD and the TSD |
| `tools/next_branches.py` | Shows which lines can start now, and which gate holds the rest |
| `tools/check_boundaries.py` | Catches a break of the module rules |

## Agents

| Agent | Model | Why this model |
| --- | --- | --- |
| Main session | `opusplan` | Opus plans, Sonnet starts the branch owners |
| `Explore` | haiku | Only searches. Replaces the built-in one |
| `branch-owner` | sonnet | Builds one approved plan and opens the pull request. Alone edits `shared/` and `brands/` |
| `server-builder` | sonnet | Follows a plan that Opus made, in `backend/` and `vps/` |
| `web-builder` | sonnet | Same, in `web/` |
| `android-builder` | sonnet | Same, in `android/` |
| `risk-reviewer` | opus | A miss here runs a command nobody approved, or leaks a token |
| `screen-checker` | sonnet | Runs both clients and works through a list |
| `scope-checker` | sonnet | Compares the branch with the PRD line by line |

## Known differences from the real Nouride

On 28 December 2026 a review compared the app's code at commit `d4629fe` with Nouride 0.8.73 (`c275ba14`). Every finding was then checked again in both sources and against the locked project design. **Nothing was run:** "confirmed" means that the code on both sides says so. What no practice server can show is tested with the list further down.

The branch owner reads the row before it plans the line, and Nouride's source again before it relies on a route. File names are those before line 2 moves them. `web/` stands for `web/src/`, `core/` and `app/` for the two Kotlin source folders.

**Status:** *open* needs work on the line named. *Falls away* means that the locked design removes the code or the need. The line says what is left to watch. A row is solved once its line is ticked in `docs/features.md`.

### Critical and high

| Id | Problem | Fix | Line | Status |
| --- | --- | --- | --- | --- |
| C1 | The old project form promises that commands still ask first. `/setup/agent` always writes the level `balanced`, at which only a short fixed list asks. `auto_on: false` doesn't change that (`web/ui/Projects.tsx`, `app/screens/ProjectScreens.kt`) | Hide the form. An agent that answers projects is at `careful`, set with `POST /api/control/agents/:id/approvals`, admin only. An own agent (F48) is switched off if that call fails | 58, 24, 32, gate G2 | Confirmed, open |
| C2 | Android removes the start `<agent>:` from a session id to find the gateway. The real id is `ses_<agent>:web:dashboard:<chat>`, so a chat started on the phone gets no live text and Stop does nothing (`app/XimoraApplication.kt`) | Never parse the id. Use `gatewayId` from the session list, as the web does. For a new chat the gateway is `web:dashboard` | 57 | Confirmed, open |
| H1 | Android has no screen for a server and always starts its practice server. It also sends nothing that Cloudflare Access accepts | Address, device token and Access service token, encrypted. The device token has the rights of the first admin | 5 | Confirmed, was planned |
| H2 | Pictures, video, sound, and TSV on Android go into the artifact frame. Nouride serves such files with `frame-ancestors 'none'`, so a frame can't show them (`web/ui/RemotePanel.tsx`, `app/screens/ArtifactScreen.kt`) | The browser's own elements and native views, with the ticket address. `media-src 'self'` in the web client's policy | 59 | Confirmed in code, open |
| H3 | An approval card can hide what is approved. `files` shows no `paths`, a request without `preview` shows no values, `clipped` and `cwd` are ignored (`web/engine/reduce.ts`, `core/Chat.kt`) | Show all six kinds (`new_file`, `overwrite`, `edit`, `command`, `files`, `params`), fall back to `params`, mark what is cut off, show the folder. No Allow button when nothing can be shown | 9 | Confirmed, open |
| H4 | The old form copies provider and model and never sends `external`, so it fails or makes another kind of agent when a coding tool answers the main agent | No agent is made for an ordinary project. F48 sends the main agent's `external` | 25, 32 | Confirmed, falls away with 25 |
| H5 | The project's folder isn't sent with a message | The folder goes with every message in the field `page` | 24 | Confirmed, was planned. The review's advice isn't followed, see below |
| H6 | A guest link leads to `/s/artifacts/`, which Access refuses | The button goes, guest links stay closed | 7 | Confirmed, falls away with 7 |
| H7 | Scheduled work carries the sender `nouride:system`. Both clients show its text as the owner's own message while it runs (`web/engine/reduce.ts`, `core/Reducer.kt`) | Treat no sender and `nouride:system` alike in both reducers, with a case in `shared/cases/reducer.json` | 57 | Confirmed, open |

**Why H5 isn't solved the way the review says.** It suggests a folder grant and the path written once into the agent's `SOUL.md`. That fits one agent per project. Here one agent answers several projects, so its `SOUL.md` can't name one folder, and a grant isn't needed because the folders lie in the agent's own private folder. The review's worry about titles and search was checked: what goes into `page` reaches the model only, and Nouride stores, names and searches the owner's words without it. The worry does hold for the fallback, the same line inside the message text. With it, each new chat needs a name of its own (TSD, Pointing the agent to the folder).

### Medium

| Id | Problem | Fix | Line | Status |
| --- | --- | --- | --- | --- |
| M1 | Only a total of 100 MB is checked. `/chat/upload` takes 10 files, 50 MB each by default | Check number, size and total before sending, and handle a 413 | 13 | Confirmed, open |
| M2 | Turns with `cause.via` `delegate` or `ask_agent` are left out live but show after a reload | Leave them out of the history too. Their approvals still show, line 9 | 57 | Confirmed, open |
| M3 | Android drops files that the agent sends back: attachments with `direction: "out"` and a `url` | Show them, and download with the session | 60 | Confirmed, open |
| M4 | Android ignores `earlier` in `/sessions/:id/turns` | Decode and show it, as the web does | 60 | Confirmed, open |
| M5 | A PDF artifact goes into Android's WebView, which has no PDF viewer | Open it in another app. A viewer of our own is F23, line 44 | 59 | Likely, open |
| M6 | An answered approval can show its buttons again after a reload, because `status` is ignored | Buttons only while `status` is pending. Fill the waiting marks from `GET /approvals` | 9 | Confirmed in code, open |
| M7 | Nouride lists an agent's artifacts only through a chat with it | Ask through a chat of the project. An artifact belongs to the project in whose chat it first appeared, so there always is one | 26 | Confirmed, mostly falls away |
| M8 | An empty purpose is refused by `/agents/:id/headline`, and the later changes are skipped | Name and purpose live in the backend. The route isn't called | 26 | Confirmed, falls away |
| M9 | The old form needs an admin and leaves half-made projects | Making a project makes no agent. F48 still needs an admin | 25, 32 | Confirmed, mostly falls away |
| M10 | "Only read by this project" promises more than Nouride's file collections give | Collections aren't used. No text makes that promise | 25, 26 | Falls away, watch the wording |
| M11 | Both practice servers repeat the clients' wrong assumptions, so passing tests don't show any of this (`web/test/fake-nouride.mjs`, `core/FakeServer.kt`) | Correct them first, then hold them to it with the contract checks | 57, 3 | Confirmed, open |

### Low, and found while checking

| Id | Problem | Fix | Line | Status |
| --- | --- | --- | --- | --- |
| L1 | Pins stay in one browser although Nouride stores them. Renaming exists too | `/sessions/:id/pin` and `/sessions/:id/title` | 36, 35 | Confirmed, was planned |
| L2 | `web/engine/types.ts` names an old Nouride commit | Name v0.8.73 | 57 | Confirmed, open |
| L3 | Android ignores live command output, the frame `output` | Show it, as the web does | 60 | Confirmed, open |
| L4 | The frame `bye` isn't handled | None. Both clients reconnect when the stream closes | none | Confirmed, harmless |
| L5 | The end of a delegated turn carries no `via` and can clear "working" on a chat that isn't open | Remember the ids of delegated turns from their start | 57 | Likely, open |
| L6 | A 401 for an account that is kept out reads as an expired Access session | Tell them apart by `error` | 33 | Confirmed, open |
| L7 | The chat list stops at 200 | `nextBefore` | 10 | Confirmed, was planned |
| N1 | `/sessions/:id/turns` returns only the newest 100 turns. `earlier` comes from the agent's stored context and isn't the full text | See whether `GET /events` gives older turns, and otherwise say where the full part begins | 60 | Confirmed, open |
| N2 | With the first message that carries `page`, Nouride also tells the agent how to link to dashboard pages | Show such a link as plain text | 25 | Confirmed, open |
| N3 | A coding tool also gets Nouride's own shell and file tools. Those follow the agent's approval level, not the tool's setting | Both settings: the level `careful`, and `risky` or `all` for the tool | 24, 32, gate G2 | Confirmed, open |

### Tests on a throwaway Nouride

For the owner, with a Nouride 0.8.73 that holds nothing real: its own machine or container, data folder and test account. Not the one in daily use. Agents never do this (`AGENTS.md`). Serve the web build and Nouride at one address with `vps/Caddyfile`. The first sensible moment is after lines 57, 58 and 9. Step 3 needs line 24 and, for an own agent, line 32.

1. **Signing in:** sign in, reload, let the session end. The sign-in screen appears, not the one for Access.
2. **A new chat on web and phone:** live text, steps, Stop, a second message while it runs, and reconnecting after Nouride restarts.
3. **A project:** once with a main agent on Nouride's own engine, once with a coding tool. Ask for `touch /tmp/x`: an approval has to appear. Then read the level in the agent's `config.toml`.
4. **Every approval preview:** a command, a very long command, an edit, a new file, several files, and a tool without a preview.
5. **Every artifact type on web and phone:** HTML, Markdown, CSV, TSV, PDF, PNG, MP4 and MP3, with the browser's console open for refusals by the policy.
6. **Work nobody typed:** a scheduled job into a chat and a helper in the background. Look live and after a reload.
7. **Uploads:** 11 files, then one of 60 MB.
8. **Guest links:** no button is left, and `/s/artifacts/` is refused from outside.
9. **Two projects:** each answers from its own folder only. This is the trial of line 4, gate G3.
10. **An account that isn't admin:** steps 2, 3 and 5. Making an own agent has to fail with a clear message.

## Good to know

- **When the PRD or TSD changes,** replace the copy in `docs/` and check the lines in `docs/features.md` that name the changed parts.
- **Everything the agents push is public,** and so are their pull requests. Strangers can comment there too. The agents only act on what you tell them in Claude Code.
- **An approved plan includes the push and the pull request.** It never includes the merge.
- **The builders edit files without asking each time.** They work in a separate worktree, and you see everything in the pull request. To be asked for each edit, remove `permissionMode: acceptEdits` from their files.
- **Several branches at once use your plan's limits faster,** and the Opus reviewer most of all. One branch at a time is fine too.
- **Permissions aren't a wall.** They match the usual form of a command. If a guard can't start, it blocks nothing. So don't keep tokens of the real Nouride or Cloudflare in the folder where the agents run.
