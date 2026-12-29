# Modules, and the line between the clients and the backend

Two rules from the owner: changing a frontend must not touch the backend, and every feature is modular. This repo has **two frontends**, so there are three builders and one contract.

## Sides and their owners

| Side | Folders | Edited by | Must not |
| --- | --- | --- | --- |
| Web | `web/` | `web-builder` | Hold a rule that Android or the backend also needs without a shared case for it |
| Android | `android/` | `android-builder` | Put anything of Android into `android/core` |
| Backend | `backend/`, `vps/` | `server-builder` | Know screens or wording, or store chat text |
| Contract | `shared/`, `brands/` | `branch-owner` alone | Change without a check that fails when a side falls behind |

`vps/` holds example settings without secrets. Nobody runs them on a server except the owner.

## The contract: `shared/`

It plays the part of an interface file. The branch owner writes it first and commits it alone, then the builders work against it.

| Part | Holds | Who fails when it breaks |
| --- | --- | --- |
| `shared/cases/` | Nouride events with the expected result | Tests in `web/` and `android/core` |
| `shared/api/<module>.json` | A request and its answers for each route of the backend, errors included | Tests in `backend/`, `web/` and `android/core` |
| `shared/words/` | Every text on the screen. English is the key | `node shared/check.mjs` |
| `shared/colors.json`, `draw.mjs`, `art/` | Colors and drawings | `node shared/check.mjs` |
| `shared/frame/frame.html` | The only page that hosts artifacts in the app | Browser tests, emulator tests |
| `brands/<name>/` | One folder per copy of the app. `ximora` is the default | `node shared/check.mjs` |

- **Fields are added, not changed.** Within one `api` number a route keeps its meaning (TSD, API rules).
- **Words come with the contract.** Builders name the texts they need, and the branch owner adds the translation. The check also fails on a word that nobody uses, so it passes only once the sides are done.
- **A changed drawing** starts in `draw.mjs`, then `node shared/draw.mjs` writes the files.

## Modules

A module is one area with the same name on every side it touches. Line 2, `base/modules`, creates these folders. Until it is merged the code is grouped by layer instead.

| Where | What is in it |
| --- | --- |
| `web/src/engine/<module>.ts` | Calls and state of that area. `engine/types.ts` stays the one contract with the screens |
| `web/src/ui/<module>/` | Its screens. Others import only `ui/<module>/index.ts`. Shared pieces stay directly in `ui/` |
| `android/core/src/main/kotlin/ximora/core/<module>/` | Calls, state and rules in plain Kotlin |
| `android/app/src/main/kotlin/ximora/app/<module>/` | Its screens. Shared pieces are in `ui/` |
| `backend/src/<module>/` | Routes, tables and jobs. Others import only `backend/src/<module>/index.ts` |

| Module | Owns |
| --- | --- |
| `transport` | Base address, sign-in state, errors, and the one place that calls the network |
| `stream` | Event stream, event rules, reconnecting, the banner |
| `chats` | List, search, history, drawing a chat, names, pins, replies |
| `sends` | Numbered sends and the "not sure" state |
| `approvals` | Pending approvals, cards, time left |
| `attachments`, `shares` | Files and camera, and what other apps share |
| `artifacts`, `versions` | Panel, frame, gallery, input, and older versions |
| `projects` | List, form, page, files, the agent that answers |
| `branches` | Branches and their summaries |
| `connection`, `settings`, `lock`, `storage` | Android: server, settings screen, app lock, data on the phone |
| `model`, `status` | The menu for model and thinking level, and messages about problems |
| `notifications` | Sender in the backend, receiver on the phone |
| `service`, `nouride`, `webfiles`, `jobs`, `backup` | Backend: frame of the service, the only code that calls Nouride, web files, jobs, backup |

**Direction:** screens → engine or core → transport. In the backend: area → `jobs` → `nouride` → `service`. Never the other way.

## How a break is caught

| Check | Catches |
| --- | --- |
| Hook in the three builder agents | An edit outside their side, or in a checkout on `main` or `dev`. It doesn't see edits made by a shell command |
| `python3 tools/check_boundaries.py` | Screens that call the network, Android code in `core`, one side importing another, a module entered by the side door, a brand's name in code |
| `python3 tools/check_boundaries.py --base origin/dev` | A `ui/` branch that touches the backend, the engine or `core` (fails), and files outside the feature's module or sides (listed) |
| `node shared/check.mjs` | Colors, drawings, words and brands that don't match |

The check reads import lines and a few names. It is no compiler, so it can miss a detour.

## What this can't separate

- **A new field is always several sides:** a rule in the backend, and a place on two screens.
- **Both clients draw everything twice.** What is shared is the contract, not the code (TSD, Shared by both clients). A changed rule needs its case in `shared/cases/` first, then both sides.
- **Changing only one client is fine** when the feature's line names only that one. Otherwise the pull request says what the other one still lacks.

## What this adds to the TSD

The TSD is unchanged. Three points here are proposals of this setup, and the owner sees them in the plans of lines 1, 2 and 17:

1. The backend's folder is `backend/`. The TSD gives it no name.
2. Code is grouped by module inside each layer. The TSD describes only the layers.
3. `shared/api/` holds the samples of the backend's routes.
