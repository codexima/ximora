"""Keep a builder agent on its own side of the project, and off main and dev.

Used by the hooks in .claude/agents/. Usage: only_paths.py <folder> [<folder> ...]
Claude Code sends the tool call as JSON on stdin. Exit code 2 blocks the call.
It works in the main checkout and in every worktree. Files outside the project,
such as temp files, are left alone.
"""

import json
import subprocess
import sys
from pathlib import Path


def checkout_of(path: Path) -> Path | None:
    """The folder of the checkout or worktree that holds this file."""
    for folder in path.parents:
        if (folder / ".git").exists():
            return folder if (folder / "docs/features.md").exists() else None
    return None


def block(reason: str) -> int:
    print(reason, file=sys.stderr)
    return 2


def main() -> int:
    allowed = [Path(folder) for folder in sys.argv[1:]]
    call = json.load(sys.stdin)
    target = call.get("tool_input", {}).get("file_path")
    if not target:
        return 0
    path = (Path(call.get("cwd") or ".") / target).resolve()
    root = checkout_of(path)
    if root is None:
        return 0
    branch = subprocess.run(["git", "branch", "--show-current"], cwd=root,
                            capture_output=True, text=True).stdout.strip()
    if branch in {"main", "dev"}:
        return block(f"{root} is on {branch}. Edit only in the worktree of your branch, and stop if you don't have its path.")
    relative = path.relative_to(root)
    if any(relative.is_relative_to(folder) for folder in allowed):
        return 0
    folders = ", ".join(f"{folder.as_posix()}/" for folder in allowed)
    return block(f"{relative.as_posix()} is outside your folders ({folders}). "
                 "Don't work around this. Report what needs to change there.")


if __name__ == "__main__":
    sys.exit(main())
