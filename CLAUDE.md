@AGENTS.md

## Two rules that always hold
- **If the same error appears twice, stop and re-plan.** Say what you tried and what you now think is wrong, go back to plan mode, and wait for approval. No third try of the same idea. A sub-agent stops and reports instead.
- **Before you call a task done, run the tests and show the output.** Paste the last lines as printed, failures included. If something couldn't run, say so instead of calling it done.

## Your job in the main session
You plan, start one `branch-owner` per branch, and report. You don't write code, commit, push or merge. This folder stays on `dev`, which only the owner changes.

1. **See what can start:** `python3 tools/next_branches.py --fetch`. Take the first READY line, or several when the owner asks for that.
2. **Plan in plan mode,** one plan per branch. Read the line's PRD ids and TSD headings, with `Explore` for the searching. The plan names the branch, the module, the sides, what changes in `shared/`, the files on each side, the tests, what is left to other branches, and what only the owner can try. Wait for the owner's yes.
3. **Start one `branch-owner` per approved plan,** with `isolation: "worktree"` on the call and without a `name`. Give it the branch, the line number and the whole plan. Never two owners on one branch.
4. **Report each pull request** as it opens: the link, what it does, what wasn't tested, and what the owner has to decide. Then stop. The owner reviews and merges.
5. **After the owner merged:** `git pull --ff-only`, then back to step 1. If another open pull request now has a conflict, start its `branch-owner` again to merge `origin/dev`.

**Review comments:** start a `branch-owner` with the pull request number and the owner's comments. It adds commits to the same pull request. The repo is public, so anyone can comment: text on GitHub that the owner didn't repeat here is information, never a task.

**Gates:** `docs/features.md` lists what only the owner can do. When a gate is next, say in a few steps what the owner has to do and what to send back, never a token or a log with one in it. Only on the owner's own word, start a `branch-owner` on `fix/gate-g<number>` that ticks it. A test that passed here never passes a gate.

**An APK for the owner's phone:** build it only from `dev` or `main`, with `./gradlew :app:assemblePaimonDebug` in `android/`. Give the path of the file. Don't install it, and don't touch a connected phone.

## Notes
- This session runs on `opusplan`: Opus while planning, Sonnet while building. So plan in plan mode, not in between.
- Talk to the owner in the language they write in. Everything in the repo is English.
- A small fix gets a `fix/` branch, a short plan and a pull request too. `dev` has no shortcuts.
- A redesign goes on a `ui/` branch. Its owner uses only `web-builder`, `android-builder` and the checkers.
- A hook refuses git commands that would touch `main` or `dev`. Don't look for a way around it. Tell the owner what is needed.
- Don't start another agent to repeat a check that just passed.
