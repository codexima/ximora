# Plan for connecting to Nouride

> Superseded by the PAIMON TSD (Claude Doc, 23 December 2026): native Android and a Preact web client. This file stays as a note on routes.

Read from the nouverse/nouride repo, commit 99aca87 (0.8.71), 23 December 2026. Nothing here has been tried on the VPS.
All routes are under `/api/control` unless stated otherwise.

## Technical decisions

**Our own interface, without assistant-ui.** That library is good for message lists, but its Claude-style example covers neither the sidebar nor artifacts, and projects would have to be built by hand anyway. Nouride sends turns with steps, approvals and follow-up messages rather than plain chat tokens, so a translator is needed either way. The library is also still 0.x and releases often.

**Not a modified dashboard.** The artifact panel there is mature and may be copied for personal use (FSL-1.1-ALv2), but a copy has to be merged again on every Nouride release. If it is ever used, the copy must not be called Nouride.

## Addresses

Nouride refuses submissions from another origin (`Sec-Fetch-Site` must be `same-origin`), and the artifact frame may only be opened from the same origin. So there is one host:

| Address | Goes to |
|---|---|
| `/paimon/*` | static files from `dist/` |
| everything else (`/api`, `/artifact`, `/dashboard`, `/s/artifacts`) | Nouride at `127.0.0.1:18254` |

Options: Tailscale Serve (automatic HTTPS, reachable only from your own devices) or Caddy. Not checked yet: whether Tailscale Serve passes the original host correctly for two paths at once. Nouride stays on loopback.

Sign-in uses the existing dashboard session (HttpOnly cookie, `Path=/`), so PAIMON never holds a password. If `GET /auth/me` refuses, go to `/dashboard/login`. The consequence is that code under `/paimon/` has the same power as the dashboard: put no third-party scripts there.

## A project = one agent + one knowledge collection

| In PAIMON | In Nouride |
|---|---|
| Create a project | `POST /setup/agent` (admin account), then `POST /knowledge` with `agents: [id]` |
| Instructions | `POST /agents/:id/files/SOUL.md` |
| Files | `POST /knowledge/:id/documents`, searched through the `memory` tool rather than read whole each time |
| Agent notes | `GET/POST /agents/:id/files/MEMORY.md` |
| Project chats | `GET /sessions?agent=:id` |
| Project artifacts | that agent's `artifacts/` folder |

What does not fit this mapping:

- **Chat memory is not separate.** In private chats, every agent remembers the same person's chats. Turning `recall` off applies to the person, not to one agent. Real separation means changing Nouride.
- **A chat cannot move to another project**, because a session belongs to its agent.
- A new agent may run commands unless `allow_exec: false` is sent. PAIMON should send `false` and `auto_on: false` by default.

## Artifacts

| In PAIMON | In Nouride |
|---|---|
| Show in the panel | `POST /artifacts/view`, with the address set on the iframe |
| Edit words | `POST /artifacts/edit-view`, then `POST /artifacts/edit` |
| Markdown and CSV | `GET/POST /artifacts/text` |
| Active artifact and the agent's list | `GET/PUT /sessions/:id/artifact` |
| Card picture | `GET /artifacts/picture` |
| Sources | `GET /artifacts/sources`, `/artifacts/sources/rows` |
| Share | `GET/POST /artifacts/shares`, `/artifacts/shares/revoke`, needs `public_url` |

- **The gallery** is merged from the per-agent lists, through one session of each agent.
- **Version history** does not exist yet. Plan: a small service on the VPS that copies the artifact folder after each `write` step. Nouride asks the agent to keep copies in its working folder, but there is no route to read them.
- While a page is being written, the stream gives only its size (`generating · 4.1 KB`), not its content. So the page appears when it is finished, not line by line.

## Chats

`POST /chat/upload` → `POST /chat/send` → `GET /events/stream?frames=1&chat=&gateway=`. History comes from `GET /sessions/:id/turns`. Stop with `POST /stop`, approve with `POST /approvals/:id/{allow-once,allow-always,deny}`, choose models with `GET/POST /chat/choices` and `GET /chat/models`.

- Build the answer with `text.slice(0, from) + text`, not by appending.
- Ignore unknown event kinds, and check the major version of the protocol (now 1.x).
- `[retention] session_days` defaults to 30: a chat idle for 30 days is deleted along with its files. Set `0` to keep chats forever.
- Renaming a private chat and pinning have no route yet. Pins are kept in the browser.
- Voice: record in the browser (needs HTTPS) and upload it as audio. Transcription works when `[media] transcribe_provider` is set.

## Order of work

1. `src/engine/nouride.ts` for chats: sign-in, list, send, stream, stop, approvals, models.
2. The real artifact panel: show, edit, point, sources, share.
3. Projects: create the agent and its collection, instructions, files, notes.
4. Install on the phone: manifest, icon, service worker, then voice recording.
5. The artifact version store.

Step 1 touches the VPS, so it waits for Aan's approval.
