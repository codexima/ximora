# Git: branches, worktrees and pull requests

Set by the owner on 28 December 2026: the owner alone holds `main` and `dev`, and each branch has its own sub-agent that opens a pull request to `dev`.

```
feature/connection ──PR──┐
feature/approvals ───PR──┼──▶ dev ──PR──▶ main
base/backend ────────PR──┘     │            │
   one agent each        owner merges   owner merges
```

## Who does what

| | `main` | `dev` | `feature/` `base/` `ui/` `fix/` |
| --- | --- | --- | --- |
| Holds | What the owner's phone and VPS run | Everything reviewed so far | One line of `docs/features.md`, or one fix |
| Changed by | The owner | The owner | Its `branch-owner` |
| How | Pull request from `dev` | Pull request from a branch | Commits in its own worktree |

- **The owner** approves plans, reviews and merges every pull request, passes the gates, installs things on the phone and the VPS, and decides when `dev` goes to `main`.
- **The main session** plans, starts branch owners and reports. It writes no code and makes no commits.
- **A branch owner** may commit and push on its own branch and open one pull request to `dev`. The yes to the plan covers that. It covers nothing more.

## Branch rules

1. **Start from `origin/dev`, end in `dev`.** Never start from `main` or from another open branch.
2. **Names:** `feature/<name>` and `base/<name>` as written in `docs/features.md`, `ui/<name>` for a change of look or layout only, `fix/<name>` for a bug on `dev`. Small letters, digits and hyphens.
3. **A line can start when all its "after" lines are merged and its gates are ticked on `dev`.** An open pull request doesn't count. `python3 tools/next_branches.py --fetch` shows what is ready.
4. **At most three branches open at once,** counting pull requests that wait for the owner. Two open branches never share a module.
5. **While pull requests wait,** start another ready line. If none is ready, stop and say which pull request or gate is holding things up.
6. **Commits:** the contract in `shared/` first, then the backend, then the web, then Android. The last commit ticks the branch's own line, so the tick reaches `dev` only with the owner's merge.
7. **Catch up by merging, never by rebasing:** `git merge origin/dev` before the pull request, and again when GitHub shows a conflict. No force-push.
8. **A `ui/` branch never touches `backend/`, `web/src/engine/` or `android/core/`.** The check fails if it does.
9. **A change that others depend on goes first.** A new optional field may go in as its own commit. Anything that changes existing callers becomes its own `base/` or `fix/` branch and pull request, and the feature waits for it.
10. **Commits carry the owner's name only.** No co-author line and no "Generated with" line. Never change the git configuration, and don't sign commits unless it already does.

## How branches stay apart

- **Folder:** each branch owner works in its own worktree under `.claude/worktrees/`. The main checkout stays on `dev`.
- **Ports:** the practice Nouride uses 4100 plus the line number, with `PORT=`. The backend uses 18300 plus the line number. 18260 and 18254 belong to a real installation.
- **Database:** the backend's data folder in development is `backend/.data/` inside the worktree. `base/backend` builds this.
- **Settings:** `.worktreeinclude` copies `docs/prd.md`, `docs/tsd.md`, `.env` and `android/local.properties` into each new worktree. Git ignores all four, and the last two hold development values only.
- **Packages:** run `npm ci` in `web/` once per worktree. Gradle shares its downloads by itself.
- **The emulator is one for everybody.** Only one branch at a time runs emulator tests. If it is busy, say so and go on with something else.
- **`docs/features.md`:** each branch changes one line, its own.

## The pull request

- One branch, one pull request, always to `dev`. The title is the line number and what it does, like `9. Approvals with time left`.
- The text follows `.github/pull_request_template.md`.
- Open it only when every item under "Done means" in `AGENTS.md` holds. Otherwise stop and report.
- **Review comments:** the owner says "handle the comments on pull request 12". The main session starts a `branch-owner` for that branch, which adds commits to the same pull request.
- **After the merge** the owner deletes the branch on GitHub. The main session runs `git pull --ff-only` on `dev` and takes the next ready line.

## From `dev` to `main`

The owner opens the pull request from `dev` to `main` when `dev` works as a whole. Use **Create a merge commit**, here and for branches. A squash gives the two branches different histories, and the next pull request then shows old changes again.

## What the owner sets on GitHub

Agents don't do this and can't check it.

1. **Default branch:** `dev`.
2. **One ruleset for `main` and `dev`:** require a pull request, block force pushes, restrict deletions, allow only merge commits. Leave the bypass list empty, because the agents use the owner's GitHub sign-in and would get the bypass too.
3. **Required approvals: 0.** GitHub doesn't let an author approve their own pull request.
4. **Workflows from strangers:** under Settings, Actions, General, require approval for all external contributors. The repo is public, so anyone can open a pull request.
5. **Required status checks:** after line 1 is merged, require the one check `all-checks` in the ruleset. It always answers, also when a side was skipped.
6. **Environment `release`,** for the signing secrets: allowed for the branches `main` and `dev` only, with the three secrets as environment secrets, never as repository secrets. Make it before the Packages workflow runs for the first time, because GitHub creates a missing one without any limit. The steps are in the README, under "Installing the app on a phone".
7. **If the repo ever becomes private,** rulesets need a paid GitHub plan. Without one, only the hooks below guard `main` and `dev`. A free plan also ignores the environment `release` on a private repo, so APKs would be signed with a one-off key.

## What guards this

| Guard | Stops | Doesn't stop |
| --- | --- | --- |
| `.claude/hooks/git_guard.py` | Agents that commit on, push to or merge into `main` or `dev`, force-push, merge a pull request, or change secrets, releases and settings on GitHub | A script that calls git itself |
| Permissions in `.claude/settings.json` | The usual form of the same commands, and commands that reach a server | Unusual forms |
| `.claude/hooks/only_paths.py` | A builder that edits outside its side, or in a checkout on `main` or `dev` | Edits made by a shell command |
| Ruleset on GitHub | Any direct push to `main` or `dev` | Pressing Merge with the owner's sign-in |

The last cell is the one real gap: GitHub can't tell the owner from an agent that uses the owner's sign-in. A separate GitHub account for the agents closes it. It's optional.
