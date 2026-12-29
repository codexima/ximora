"""Show which lines of docs/features.md can start now.

    python3 tools/next_branches.py           use what git already knows
    python3 tools/next_branches.py --fetch   ask GitHub first

A line is done when it is ticked on dev, so only after the owner merged it. Gates (G1, G2 ...)
are ticked in the same file, on the owner's word.
Needs Python 3.11+ and git, nothing else.
"""

import argparse
import re
import subprocess
import sys
from pathlib import Path

LIMIT = 3  # open branches at once, pull requests that wait for the owner included
GATE = re.compile(r"^- \[([ x])\] G(\d+)\. (.+)", re.M)
LINE = re.compile(r"^- \[([ x])\] (\d+)\. `([^`]+)`(?: · Module: ([\w, ]+?))? · ", re.M)


def git(root: Path, *args: str) -> str | None:
    done = subprocess.run(["git", *args], cwd=root, capture_output=True, text=True)
    return done.stdout if done.returncode == 0 else None


def numbers(text: str) -> tuple[set[int], set[int]]:
    """Read "1 to 3, 5, G2" as lines and gates."""
    needs: set[int] = set()
    for low, high in re.findall(r"(?<![G\d])(\d+)(?: to (\d+))?", text):
        needs |= set(range(int(low), int(high or low) + 1))
    return needs, {int(g) for g in re.findall(r"G(\d+)", text)}


def read_lines(text: str) -> dict[int, dict]:
    starts = list(LINE.finditer(text))
    lines = {}
    for i, m in enumerate(starts):
        end = starts[i + 1].start() if i + 1 < len(starts) else len(text)
        block = text[m.start():end]
        after = re.search(r"· after ([\dG, to]+)\*", block)
        needs, gates = numbers(after[1] if after else "")
        lines[int(m[2])] = {
            "done": m[1] == "x", "branch": m[3], "after": needs, "gates": gates,
            "modules": set(re.findall(r"\w+", m[4] or "")),
            "waits": (w := re.search(r"\*\*(Waits for [^*]+?)\.?\*\*", block)) and w[1],
        }
    return lines


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--fetch", action="store_true", help="run git fetch first")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    options = parser.parse_args()
    root = options.root
    if options.fetch and git(root, "fetch", "--prune", "origin") is None:
        print("Couldn't reach GitHub. This is the last known state.")

    for ref in ("origin/dev", "dev"):
        if text := git(root, "show", f"{ref}:docs/features.md"):
            break
    else:
        sys.exit("There is no dev branch yet. The owner creates it (docs/agent-setup.md).")
    lines = read_lines(text)
    passed = {int(g[2]) for g in GATE.finditer(text) if g[1] == "x"}
    known_gates = {int(g[2]): g[3] for g in GATE.finditer(text)}

    refs = (git(root, "for-each-ref", "--format=%(refname)", "refs/heads", "refs/remotes/origin") or "").split()
    known = {re.sub(r"^refs/(heads|remotes/origin)/", "", r) for r in refs}
    unmerged = (git(root, "for-each-ref", "--format=%(refname)", f"--no-merged={ref}",
                    "refs/heads", "refs/remotes/origin") or "").split()
    extra = {re.sub(r"^refs/(heads|remotes/origin)/", "", r) for r in unmerged}
    listed = {line["branch"] for line in lines.values()}
    extra = {b for b in extra - listed if re.match(r"(feature|base|ui|fix)/", b)}

    done = {n for n, line in lines.items() if line["done"]}
    opened = {n: line for n, line in lines.items() if n not in done and line["branch"] in known}
    busy = {m: line["branch"] for line in opened.values() for m in line["modules"]}
    room = LIMIT - len(opened) - len(extra)

    print(f"Read from {ref}: {len(done)} of {len(lines)} merged, {len(opened) + len(extra)} of {LIMIT} branches open")
    for n, line in opened.items():
        print(f"OPEN   {n}. {line['branch']}")
    for branch in sorted(extra):
        print(f"OPEN   {branch}")
    ready = 0
    waiting: set[int] = set()
    for n, line in lines.items():
        if n in done or n in opened or not line["after"] <= done:
            continue
        if shut := sorted(line["gates"] - passed):
            waiting |= set(shut)
            print(f"GATE   {n}. {line['branch']}: waits for {', '.join(f'G{g}' for g in shut)}")
            continue
        clash = sorted({busy[m] for m in line["modules"] if m in busy})
        if line["waits"]:
            print(f"ASK    {n}. {line['branch']}: {line['waits']}")
        elif clash:
            print(f"HOLD   {n}. {line['branch']}: same module as {', '.join(clash)}")
        elif room <= 0:
            print(f"HOLD   {n}. {line['branch']}: {LIMIT} branches are open already")
        else:
            print(f"READY  {n}. {line['branch']}")
            ready += 1
            room -= 1
            busy |= {m: line["branch"] for m in line["modules"]}
    for g, what in known_gates.items():
        needed, others = numbers(what.partition(" Needs ")[2])
        if g not in passed and needed <= done and others <= passed:
            print(f"OWNER  G{g} can be passed now: {what.partition(' Needs ')[0]}")
    for g in sorted(waiting - set(known_gates)):
        print(f"ASK    G{g} isn't in docs/features.md")
    if not ready:
        print("Nothing can start until the owner merges, passes a gate or decides something above.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
