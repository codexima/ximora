"""Keep agents away from main and dev. The owner alone changes those two branches.

Runs before every shell command (see .claude/settings.json). Claude Code sends
the call as JSON on stdin. Exit code 2 blocks the command. The rules are in
docs/git.md. This catches mistakes; the rules on GitHub are the real lock.
"""

import json
import re
import shlex
import subprocess
import sys
from pathlib import Path

PROTECTED = {"main", "dev"}
BRANCH = re.compile(r"(feature|base|ui|fix)/[a-z0-9][a-z0-9-]*")
MOVES_BRANCH = {"commit", "merge", "rebase", "cherry-pick", "revert", "reset", "am"}
GIT_VALUE = {"-C", "-c", "--git-dir", "--work-tree", "--namespace"}
PUSH_VALUE = {"-o", "--push-option", "--repo", "--receive-pack", "--exec"}


class Blocked(Exception):
    pass


def commands(text: str) -> list[list[str]]:
    """Split a shell line into simple commands, each a list of words."""
    text = re.sub(r"\d*>&\d+|&>>?", " ", text.replace("\\\n", " "))  # 2>&1 isn't a separator
    lexer = shlex.shlex(text, posix=True, punctuation_chars=";&|()\n")
    lexer.whitespace, lexer.whitespace_split, lexer.commenters = " \t\r", True, ""
    found: list[list[str]] = [[]]
    for word in lexer:
        if word and set(word) <= set(";&|()\n"):
            found.append([])
        elif re.fullmatch(r"\d*[<>]+", word):
            found[-1].append("")  # the next word is a file name
        elif found[-1][-1:] == [""]:
            found[-1][-1:] = []
        elif not re.match(r"\d*[<>]", word):
            found[-1].append(word)
    return [words for words in found if words]


def current_branch(folder: Path) -> str:
    done = subprocess.run(["git", "branch", "--show-current"], cwd=folder,
                          capture_output=True, text=True)
    return done.stdout.strip()


def short(ref: str) -> str:
    return ref.removeprefix("refs/heads/")


def check_push(args: list[str], branch: str) -> None:
    plain, skip = [], False
    for arg in args:
        if skip:
            skip = False
        elif arg in PUSH_VALUE:
            skip = True
        elif arg.startswith("--force") or re.fullmatch(r"-[a-z]*[fd][a-z]*", arg) \
                or arg in {"--delete", "--all", "--branches", "--mirror", "--prune", "--tags"}:
            raise Blocked(f"git push {arg} isn't for agents.")
        elif not arg.startswith("-"):
            plain.append(arg)
    targets = plain[1:] or [branch]
    for target in targets:
        if target.startswith(("+", ":")):
            raise Blocked("Force pushing and deleting branches on GitHub is the owner's.")
        name = short(target.split(":")[-1])
        name = branch if name in {"HEAD", "@"} else name
        if name in PROTECTED:
            raise Blocked(f"Agents never push to {name}. Push your own branch and open a pull request to dev.")
        if not BRANCH.fullmatch(name):
            raise Blocked(f"'{name}' isn't a branch name from docs/git.md (feature/, base/, ui/ or fix/).")
        if name != branch:
            raise Blocked(f"You are on '{branch or 'no branch'}'. Push only the branch you are on.")


def check_git(words: list[str], folder: Path) -> None:
    rest = words[1:]
    while rest and rest[0].startswith("-"):
        if rest[0] == "-C" and len(rest) > 1:
            folder = folder / rest[1]
        rest = rest[2:] if rest[0] in GIT_VALUE else rest[1:]
    if not rest:
        return
    action, args = rest[0], rest[1:]
    branch = current_branch(folder) if folder.is_dir() else ""
    if action == "push":
        check_push(args, branch)
    elif action in MOVES_BRANCH and branch in PROTECTED:
        raise Blocked(f"This folder is on {branch}, which only the owner changes. Work on a branch in its own worktree.")
    elif action == "pull" and branch in PROTECTED and "--ff-only" not in args:
        raise Blocked(f"On {branch}, use git pull --ff-only.")
    elif action == "branch" and any(re.fullmatch(r"-[a-zA-Z]*[fdDmMcC][a-zA-Z]*|--(force|delete|move|copy)", a) for a in args) \
            and PROTECTED & {short(a) for a in args}:
        raise Blocked("main and dev can't be moved, renamed or deleted here.")
    elif action in {"switch", "checkout"} and {"-C", "-B", "--force-create"} & set(args) and PROTECTED & set(args[:2]):
        raise Blocked("main and dev can't be recreated here.")
    elif action == "update-ref" and PROTECTED & {short(a) for a in args}:
        raise Blocked("main and dev can't be moved here.")


OWNERS_GH = {"secret", "variable", "release", "ruleset", "ssh-key", "gpg-key", "auth"}


def check_gh(words: list[str]) -> None:
    line = " ".join(words)
    if words[1:2] and words[1] in OWNERS_GH and words[1:3] != ["auth", "status"]:
        raise Blocked(f"gh {words[1]} is the owner's. Say what is needed instead.")
    if words[1:2] == ["repo"] and words[2:3] and words[2] not in {"view", "list"}:
        raise Blocked("The repository's settings are the owner's.")
    if words[1:3] == ["pr", "merge"] or (words[1:2] == ["api"] and re.search(r"/merges?\b|mergePullRequest|/git/refs", line)):
        raise Blocked("The owner merges pull requests. Report the link instead.")
    if words[1:3] == ["pr", "review"] and {"--approve", "-a"} & set(words):
        raise Blocked("The owner reviews pull requests.")
    if words[1:3] in (["pr", "create"], ["pr", "edit"]):
        base = re.search(r"(?:--base|-B)[ =](\S+)", line)
        if (base and base.group(1) != "dev") or (words[2] == "create" and not base):
            raise Blocked("Every pull request from an agent goes to dev: add --base dev.")


def check(text: str, folder: Path) -> None:
    for words in commands(text):
        while words and re.fullmatch(r"\w+=.*", words[0], re.S):
            words = words[1:]
        while words and words[0] in {"command", "env", "exec", "sudo", "time", "then", "do", "else", "!", "{"}:
            words = words[1:]
        if not words:
            continue
        tool = Path(words[0]).name
        if tool == "cd" and len(words) > 1:
            folder = folder / Path(words[1]).expanduser()
        elif tool == "git":
            check_git(words, folder)
        elif tool == "gh":
            check_gh(words)
        elif tool in {"sh", "bash", "zsh"} and "-c" in words[:-1]:
            check(words[words.index("-c") + 1], folder)


def main() -> int:
    call = json.load(sys.stdin)
    text = call.get("tool_input", {}).get("command") or ""
    if not re.search(r"\b(git|gh)\b", text):
        return 0
    try:
        check(text, Path(call.get("cwd") or "."))
    except Blocked as reason:
        print(reason, file=sys.stderr)
        return 2
    except ValueError:
        print("This git or gh command can't be read safely. Split it up, and put long text in a file "
              "(git commit -F, gh pr create --body-file).", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
