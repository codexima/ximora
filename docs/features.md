# Features, in build order

One line is one branch, one branch owner and one pull request to `dev`. `python3 tools/next_branches.py --fetch` reads this file and says what can start.

A number is only a name. The order on the page counts, and lines 57 to 60 were added later at the place where they are needed.

- **PRD** ids are in `docs/prd.md`. **TSD** names are headings in `docs/tsd.md`.
- **Module** and **Sides** are explained in `docs/modules.md`. Two open branches never share a module.
- Ids such as **C2** or **H3** are findings of a review against Nouride 0.8.73. Each has a row with problem and fix in `docs/agent-setup.md`, "Known differences from the real Nouride". A line that names one is done only when that row is solved.
- **after** names what has to be merged into `dev` first. `G` numbers are the gates below.
- Built already and not listed: F2, F4 without pictures, video and sound, F5, F11, F42, F43, F44, and the web half of F1, F10 and F15. All of it only against practice servers, and those answer differently from the real Nouride until line 57.
- The code still has the old shape, one agent per project. Line 58 hides its form, and lines 24 to 26 replace it. Until then, don't extend it.

## Gates: only the owner can pass these

An agent never does a gate, and never ticks one on its own judgement. When the owner says a gate is passed, a `fix/gate-g<number>` branch ticks it and changes nothing else.

- [ ] G1. The VPS guide is done: tunnel and Access refuse strangers, `session_days = 0`, `public_url` and `trusted_proxies` are set, and the web client opens the real Nouride.
  Until lines 9, 57 and 58 are merged, use it only to read and try chats: make no project there, and answer approvals in the Nouride dashboard, because a card in Ximora can still hide a part of the request.
- [ ] G2. In the Nouride dashboard, every agent that may answer projects is set to "Careful: ask before anything new" and has a purpose line. If a coding tool answers it, that tool is also set to "Ask when risky". One of the two settings alone isn't enough (C1, N3).
- [ ] G3. The trial with two projects ran on the real Nouride, and the owner accepted the result. Needs line 4.
- [ ] G4. The signing key exists, is backed up by the owner, and signs the APKs for the owner's phone.
- [ ] G5. Phase 0 is passed: the owner's phone signs in to the real Nouride, streams an answer and opens one artifact. Needs line 5, G1, G4.
- [ ] G6. The Firebase project exists, and the owner said yes to an admin token of the backend's own.
- [ ] G7. The place for backups outside the VPS is chosen, question 2 in the PRD.
- [ ] G8. Phase 1 is passed: every must-have of the PRD works on the owner's phone and on the web, with Claude Code and with Codex. This includes F36. The 14 days start here. Needs lines 1 to 28, 57 to 60.

## Groundwork and phase 0

None of these needs the VPS. They run against the practice servers.

- [ ] 1. `base/project` · Module: project · Sides: web, android · CI on every pull request to `dev` and `main`, commands that work on the owner's machine, version numbers for local APKs · *TSD Tests, Installing and updating · after nothing*
  Today CI runs only on a push to `main`, and never runs the browser scenarios. `web/test/e2e` brings its own Chromium for Linux, so it can run in CI and on the owner's machine as it is. The repo is public: use the `pull_request` trigger, never `pull_request_target`, and give those jobs no secrets. A local APK always gets version 0.2.1, lower than the ones from GitHub, so give local builds a rising number. Correct the commands in `AGENTS.md`.
- [ ] 2. `base/modules` · Module: project · Sides: web, android · Split today's code into the module folders of `docs/modules.md`, with no change in behaviour · *TSD Structure · after 1*
  Moves only. Every test passes unchanged except for import paths.
- [ ] 57. `base/real-shapes` · Module: contract, chats, stream · Sides: web, android · Both practice servers answer like the real Nouride 0.8.73, and the client rules that they hid are fixed: C2, H7, M2, M11, L2, L5 · *PRD F2, F9 · TSD What exists today, One history on web and phone, Tests · after 2*
  Before everything that rests on it. First correct `web/test/fake-nouride.mjs` and `FakeServer.kt`: session ids `ses_<agent>:web:dashboard:<chat>`, the sender `nouride:system`, turns with `cause.via`, all six preview kinds with `clipped`, the file policy with `frame-ancestors 'none'`, 10 files of 50 MB, 100 turns plus `earlier`. Run the tests and show which ones fail now. Then add cases to `shared/cases/reducer.json` and fix the rules in both clients until all pass. What lines 9, 13, 59 and 60 fix gets its test there, not here.
- [ ] 58. `feature/hide-old-project-form` · Module: projects · Sides: web, android · No client can make a project the old way any more, and no text promises that commands ask first: C1 · *PRD F7, Known gaps · TSD An agent that answers projects must ask · after 2*
  Remove the button, the form and its texts, not only the promise. Existing projects stay readable. Line 25 brings the new form.
- [ ] 3. `base/contract-checks` · Module: contract · Sides: web, android · One set of checks for both practice servers, which can also run against a real Nouride · *TSD Tests, Living with Nouride's changes · after 57*
  M11. Covers every difference in the table of `docs/agent-setup.md`, so the practice servers can't drift again. The owner runs it against the real one. It reads its address and token from the environment and never prints them.
- [ ] 4. `feature/project-trial` · Module: trial · Sides: vps · A small script for the trial with two projects, with a clear report · *TSD Order of work, Pointing the agent to the folder, Choosing the agent · after 1*
  Agents write it and test it against a practice server. Only the owner runs it on the VPS, for G3. It first checks that the agent is at `careful`, and says so when it isn't: at `balanced` the check "Asking" can't pass (C1).
- [ ] 5. `feature/connection` · Module: connection · Sides: android · Connect the phone to a real server, with both tokens encrypted · *PRD F45, F1 · TSD Connecting to the server, Signing in on Android · after 57*
  H1. The device token signs in as Nouride's first admin, so it has full rights: treat it like a password. The WebView of artifacts needs no Access header, because `/artifact/` is open with a ticket.
- [ ] 6. `feature/android-settings` · Module: settings · Sides: android · One settings button: theme, language, connection, isolation test · *PRD Simpler screens, F43 · TSD Simpler screens, Languages · after 2*

## Phase 1, clients

- [ ] 7. `feature/no-guest-link` · Module: artifacts · Sides: web · Remove the guest link button, its panel and its calls · *PRD Simpler screens · TSD Simpler screens · after 2*
  This settles H6. The tunnel gets no rule for `/s/artifacts/`.
- [ ] 8. `feature/one-stream` · Module: stream · Sides: android · Android listens to every chat over one connection, like the web · *PRD F34 · TSD One history on web and phone, Streaming and reconnecting, Life of the app · after 57*
- [ ] 9. `feature/approvals` · Module: approvals · Sides: web, android · Ask for pending approvals, show the time left and the whole request, and show approvals of agents that work in the background · *PRD F3 · TSD Approvals, Accessibility in both clients · after 3*
  H3 and M6: every preview kind, `paths`, `cwd`, a mark for `clipped`, and `params` when there is no preview. No Allow button when there is nothing to show, and none after a reload unless `status` is still pending.
- [ ] 10. `feature/chat-paging` · Module: chats · Sides: web, android · The chat list goes on past 200 · *PRD F9 · TSD Projects · after 2*
  L7: `/sessions` returns `nextBefore` for the next page.
- [ ] 60. `feature/full-history` · Module: chats · Sides: web, android · Older history and files from the agent show on the phone, and long chats are as complete as Nouride allows · *PRD F9, F34 · TSD One history on web and phone, Drawing long and streaming chats · after 57*
  M3, M4 and L3 on Android: attachments with `direction: "out"` and their `url`, `earlier`, and live command output. N1 for both: `/sessions/:id/turns` stops at 100 turns. Read in Nouride's source whether `GET /events`, filtered by chat, gives the older ones, and otherwise say in the chat where the full part begins.
- [ ] 11. `feature/long-chats` · Module: chats · Sides: web, android · Long and streaming chats stay smooth, and Android draws from the bottom · *TSD Drawing long and streaming chats · after 8, 60*
- [ ] 12. `feature/calm-banner` · Module: stream · Sides: web, android · "Reconnecting" only after 5 seconds, and then for at least 2 · *PRD F2 · TSD Streaming and reconnecting · after 8*
- [ ] 13. `feature/attachments` · Module: attachments · Sides: web, android · Camera and attachments that survive Android ending the app, and Nouride's limits checked in both clients · *PRD F8 · TSD Life of the app, What Cloudflare can see · after 57*
  M1: at most 10 files with a message, 50 MB each by default, 100 MB together. Say which file is too much before anything is sent, and handle a 413 anyway, because the owner can change the limit in Nouride.
- [ ] 14. `feature/drafts` · Module: storage · Sides: android · Drafts survive the app being ended · *PRD F1 · TSD Life of the app, Tables on the phone · after 5*
- [ ] 15. `feature/app-lock` · Module: lock · Sides: android · Fingerprint or PIN after 5 minutes in the background · *PRD F35 · TSD Life of the app · after 5*
- [ ] 16. `base/web-chunks` · Module: webbuild · Sides: web · Panels load when first opened, and the size check counts the first page only · *TSD Staying under 80 kB · after 2*

- [ ] 59. `feature/media-artifacts` · Module: artifacts · Sides: web, android, vps · Pictures, video, sound and TSV open as artifacts, and a PDF opens in another app on the phone · *PRD F4 · TSD Artifacts on Android · after 57*
  H2 and M5. Web: `<img>`, `<video>` and `<audio>` with the ticket address, and `media-src 'self'` in the policy of `vps/Caddyfile`, which line 19 takes over. Android: its own picture, video and sound views, no frame. A player library is a new dependency, so ask first. HTML stays in the frame, and so does a PDF on the web.

## Phase 1, backend

Merging a line here installs nothing. The owner installs the backend on the VPS when its connection tests pass.

- [ ] 17. `base/backend` · Module: service · Sides: backend, vps · The Bun service: settings, session check, API rules, health, database steps, limits, logs, CI · *TSD Thin backend, API rules, Data model, Running it on the VPS · after 3*
- [ ] 18. `feature/pass-on` · Module: nouride · Sides: backend · Pass a fixed list of routes and the event stream on to Nouride · *PRD F34 · TSD Routes, Sign-in and approvals through the backend, Streaming through the backend · after 17*
- [ ] 19. `feature/web-files` · Module: webfiles · Sides: backend, vps · Serve the web client with today's headers, and keep the files of two earlier versions · *TSD Running it on the VPS, Staying under 80 kB · after 17*
- [ ] 20. `base/jobs` · Module: jobs · Sides: backend · Work in steps that survives a restart · *TSD Data model · after 17*
- [ ] 21. `feature/backup` · Module: backup · Sides: backend, vps · Daily backup and a tested restore · *TSD Backup and restore · after 17*
  The copy outside the VPS stays a clearly marked empty setting until G7.
- [ ] 22. `feature/through-backend` · Module: transport · Sides: web, android · Both clients use `/ximora/api/n` instead of `/api/control` · *TSD Living with Nouride's changes, API rules · after 8, 18, 19, G5*
  From this merge on, a new APK or web package needs the backend on the VPS. Say so in the pull request.
- [ ] 23. `feature/numbered-sends` · Module: sends · Sides: backend, web, android · A message is never lost and never sent twice · *PRD F2 · TSD Sending without losing or doubling a message · after 22*
- [ ] 24. `base/project-store` · Module: projects · Sides: backend · Projects as folders: create, pick the agent, the line in every message, chats by prefix, files · *PRD F6, F7, How a project works · TSD Projects · after 18, 20, G2, G3*
  An agent can be picked only at the level `careful`, and with `risky` or `all` if a coding tool answers it (C1, N3). The folder goes into `page`, never into the message text (H5).
- [ ] 25. `feature/new-project` · Module: projects · Sides: web, android · Project list and a form with name and purpose only. The old one-agent-per-project code goes · *PRD F6, F7, F47, Simpler screens · TSD Projects, Which agents show, Simpler screens · after 22, 24, 58*
  H4 and M9 go away with the old code, because no agent is made here. M10 goes with it: no text says that files are "only read by this project". N2: a link to a page of Nouride's dashboard in an answer is shown as plain text.
- [ ] 26. `feature/project-page` · Module: projects · Sides: backend, web, android · The project page: chats, files, instructions, artifacts · *PRD F6, F7, Simpler screens · TSD Projects, Simpler screens · after 25*
  M7: Nouride lists artifacts only through a chat, so ask through one of the project's chats. M8: name and purpose live in the backend, so `/agents/:id/headline` isn't called. M10: no text says that files are "only read by this project", because separation is a rule the agent follows and not a wall.
- [ ] 27. `base/push-sender` · Module: notifications · Sides: backend · The small Firebase sender, adapted from happy with its license notice · *PRD F17 · TSD Sending to Firebase, Secrets held by the backend, Ideas from other projects · after 20, G6*
- [ ] 28. `feature/notifications` · Module: notifications · Sides: backend, android · A notice when an answer is ready or an approval waits, with the app closed · *PRD F17 · TSD Notifications · after 9, 15, 22, 27*

## Phase 2, in the PRD's order

- [ ] 29. `feature/artifact-versions` · Module: versions · Sides: backend, web, android · Version history, and restore an old version · *PRD F16 · TSD Artifact versions · after 20, 22*
- [ ] 30. `feature/add-to-project` · Module: projects · Sides: backend, web, android · Add an artifact to a project · *PRD F41, Add to project · TSD Artifacts as project reading · after 26, 29*
- [ ] 31. `feature/change-agent` · Module: projects · Sides: backend, web, android · Change who answers a project, without a list · *PRD F21 · TSD Changing the agent, When the agent cannot answer · after 26*
- [ ] 32. `feature/own-agent` · Module: projects · Sides: backend, web, android · A project with an agent of its own, after the owner's yes · *PRD F48 · TSD Choosing the agent · after 31*
  C1, H4 and N3: three calls, `/setup/agent` with the main agent's `external`, then `/agents/:id/approvals` with `careful`, then `/agents/:id/cli` with `risky` for a coding tool. Test each failure: the agent ends up switched off, and the screen says so. All three need an admin (M9).
- [ ] 33. `feature/status-messages` · Module: status · Sides: web, android · A message only when the agent or the connection has a problem · *PRD F24, Simpler screens · TSD Simpler screens, Failures · after 22*
  L6: a 401 whose `error` says that the account is kept out is not an expired Access session.
- [ ] 34. `feature/hide-project` · Module: projects · Sides: backend, web, android · Deleting only hides a project, and "Hidden projects" brings it back · *PRD F46, Delete a project · TSD Projects · after 26*
- [ ] 35. `feature/rename-chat` · Module: chats · Sides: web, android · Rename a chat · *PRD F37 · TSD Names, pins and replies · after 22*
  L1: `PUT /sessions/:id/title`.
- [ ] 36. `feature/pins` · Module: chats · Sides: web, android · Pins kept by Nouride instead of one browser · *PRD F38 · TSD Names, pins and replies · after 22*
  L1: `PUT` and `DELETE /sessions/:id/pin`.
- [ ] 37. `feature/reply` · Module: chats · Sides: web, android · Reply to one message · *PRD F39 · TSD Names, pins and replies · after 22*
- [ ] 38. `feature/branches` · Module: branches · Sides: backend, web, android · Branch from an answer, and bring an editable summary back · *PRD F40, Chat branching · TSD Branches · after 20, 22*
- [ ] 39. `feature/export-artifact` · Module: artifacts · Sides: web, android · Download or send as HTML, Markdown or PDF · *PRD F26 · after 22*
- [ ] 40. `feature/model-menu` · Module: model · Sides: web, android · One small menu for model and thinking level, and no names while it is closed · *PRD F15, Simpler screens · TSD Simpler screens, Changing the subscription · after 22*
- [ ] 41. `feature/receive-shares` · Module: shares · Sides: android · Text and photos shared from other apps land in the message box · *PRD F12 · after 13, 22*
- [ ] 42. `feature/offline-reading` · Module: storage · Sides: android · The latest 20 chats open in flight mode · *PRD F14 · TSD Life of the app, Tables on the phone · after 14, 22*
- [ ] 43. `feature/point-and-edit` · Module: artifacts · Sides: android · Point at a part of an artifact, or edit its text · *PRD F10 · TSD Artifacts on Android · after 22*
- [ ] 44. `feature/artifact-types` · Module: artifacts · Sides: web, android · PDF, highlighted code, SVG and Mermaid · *PRD F23 · after 16, 22*
- [ ] 45. `feature/artifact-input` · Module: artifacts · Sides: backend, web, android · Ticks, notes and numbers are remembered · *PRD F25 · TSD Input saved in artifacts · after 29*

## Phase 3, one at a time

- [ ] 46. `feature/voice` · Module: voice · Sides: web, android · Talk to the app · *PRD F18 · after 28, G8* **Waits for the owner to pick it**
- [ ] 47. `feature/home-screen` · Module: home · Sides: android · An artifact on the phone's home screen · *PRD F19 · after 28, G8* **Waits for the owner to pick it**
- [ ] 48. `feature/private-projects` · Module: projects · Sides: backend, web, android · Projects with separate memory · *PRD F20 · TSD Private projects, later · after 28, G8* **Waits for the owner to pick it**
- [ ] 49. `feature/code-editor` · Module: editor · Sides: web · Edit code files · *PRD F27 · after 28, G8* **Waits for the owner to pick it**
- [ ] 50. `feature/full-search` · Module: search · Sides: web, android · Search inside chats and artifacts · *PRD F28 · after 28, G8* **Waits for the owner to pick it**
- [ ] 51. `feature/export-project` · Module: projects · Sides: backend, web, android · One download with everything of a project · *PRD F30 · after 28, G8* **Waits for the owner to pick it**
- [ ] 52. `feature/artifact-asks` · Module: artifacts · Sides: web, android · An artifact can ask the agent · *PRD F33 · after 28, G8* **Waits for the owner to pick it**

## Last of all

The owner put these four behind every other feature on 28 December 2026.

- [ ] 53. `feature/changed-files` · Module: files · Sides: web, android · The files changed in each answer · *PRD F22 · after 1 to 45, 57 to 60, G8* **Waits for the owner to say that phase 3 is done**
- [ ] 54. `feature/timeline` · Module: timeline · Sides: web, android · A project's chats, artifacts and files in order of time · *PRD F29 · after 53*
- [ ] 55. `feature/continue-elsewhere` · Module: branches · Sides: backend, web, android · Go on with another agent and a summary · *PRD F31 · after 53*
- [ ] 56. `feature/file-details` · Module: files · Sides: web, android · What changed in a file, before and after · *PRD F32 · after 53*

## In the TSD but on no line yet

Not forgotten, but the TSD names no phase, so the owner decides when: the notice that a newer APK exists (Installing and updating).
