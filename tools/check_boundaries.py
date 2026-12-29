"""Check the line between the clients, the backend and the contract, and between modules.

    python3 tools/check_boundaries.py                     check the whole project
    python3 tools/check_boundaries.py --base origin/dev   also check what this branch touched

The rules are in docs/modules.md. Needs Python 3.11+ and nothing else. It reads
import lines and a few names, so it is a guard rail and not a compiler.
Exit code 1 means a rule is broken.
"""

import argparse
import re
import subprocess
import sys
from pathlib import Path, PurePosixPath

TS = (".ts", ".tsx", ".mjs", ".js")
SKIP = {"node_modules", "build", "dist", "dist-nouride", ".gradle", ".kotlin", ".data", ".git", "worktrees"}
IMPORT_TS = re.compile(r"""(?:\bfrom\s*|\bimport\s*\(?\s*|\bnew URL\(\s*)["']([^"'\n]+)["']""")
IMPORT_KT = re.compile(r"^import ([\w.]+)", re.M)
NETWORK = re.compile(r"\b(?:fetch|XMLHttpRequest|WebSocket|EventSource|sendBeacon)\s*\(")
BRAND = re.compile(r"paimon", re.I)

# Backend folders that may call the network: Nouride, and Google for notifications.
MAY_CALL = {"nouride", "notifications"}
# The one screen file that serves artifact pages into the frame.
ARTIFACT_FRAME = "ArtifactFrame.kt"
# Files any feature branch may touch without a note.
SHARED_OK = ("docs/features.md", "shared/cases/", "shared/api/", "shared/words/",
             "web/test/fake-nouride.mjs", "web/test/e2e/", "web/src/engine/types.ts", "web/src/engine/mock.ts",
             "android/core/src/main/kotlin/ximora/core/FakeServer.kt")
# A ui/ branch changes how things look. It never touches these.
NOT_LOOK = ("backend/", "vps/", "web/src/engine/", "android/core/", "shared/cases/", "shared/api/")
SIDES = {"web": ("web/",), "android": ("android/",), "backend": ("backend/",), "vps": ("vps/",),
         "shared": ("shared/", "brands/")}


def files(root: Path, folder: str, endings: tuple[str, ...]):
    base = root / folder
    for path in sorted(base.rglob("*")) if base.is_dir() else ():
        rel = path.relative_to(root)
        if path.is_file() and path.suffix in endings and not SKIP & set(rel.parts):
            yield rel.as_posix(), path.read_text(encoding="utf-8", errors="replace")


def line_of(text: str, at: int) -> int:
    return text.count("\n", 0, at) + 1


def without_comments(text: str) -> str:
    """Blank out comments, and keep the line numbers."""
    blank = lambda m: re.sub(r"[^\n]", " ", m.group(0))
    text = re.sub(r"/\*.*?\*/", blank, text, flags=re.S)
    return re.sub(r"(?m)(?<![:\"'\w/])//[^\n]*", blank, text)


def target_of(rel: str, name: str) -> str | None:
    """The file in this repo that a relative import points at."""
    if not name.startswith("."):
        return None
    parts: list[str] = []
    for part in (PurePosixPath(rel).parent / name).parts:
        if part == "..":
            if parts:
                parts.pop()
        elif part != ".":
            parts.append(part)
    return "/".join(parts)


def side_door(target: str, prefix: str, mine: str) -> str | None:
    """The other module's name, if the import goes past its index file."""
    if not target.startswith(prefix):
        return None
    inside = target[len(prefix):].split("/")
    if len(inside) < 2 or inside[0] == mine:
        return None
    return None if len(inside) == 2 and PurePosixPath(inside[1]).stem == "index" else inside[0]


def check_ts(rel: str, raw: str) -> list[str]:
    found, text = [], without_comments(raw)
    side = rel.split("/")[0]
    is_test = "/test/" in f"/{rel}" or ".test." in rel
    inside = rel.split("/")
    mine = inside[3] if rel.startswith("web/src/ui/") and len(inside) > 4 else \
        inside[2] if rel.startswith("backend/src/") and len(inside) > 3 else ""
    for match in IMPORT_TS.finditer(text):
        target, at = target_of(rel, match.group(1)), f"{rel}:{line_of(text, match.start())}"
        if not target:
            continue
        other = target.split("/")[0]
        if other in {"web", "android", "backend"} and other != side and not is_test:
            found.append(f"{at}: {side}/ doesn't import from {other}/. What they share is in shared/")
        if rel.startswith("web/src/engine/") and target.startswith("web/src/ui/"):
            found.append(f"{at}: the engine doesn't know the screens")
        if rel.startswith("web/src/ui/") and target.startswith("web/src/engine/") \
                and not re.fullmatch(r"web/src/engine/types(\.ts)?", target):
            found.append(f"{at}: screens know only engine/types, not {target.removeprefix('web/src/')}")
        for prefix in ("web/src/ui/", "backend/src/"):
            if rel.startswith(prefix) and (module := side_door(target, prefix, mine)):
                found.append(f"{at}: import {module}/index, not what is behind it")
    if is_test:
        return found
    if rel.startswith("web/src/ui/") or (rel.startswith("backend/src/") and mine not in MAY_CALL):
        for match in NETWORK.finditer(text):
            who = "screens don't call the network, the engine does" if side == "web" else \
                "only src/nouride and src/notifications call the network"
            found.append(f"{rel}:{line_of(text, match.start())}: {who}")
    return found


def check_kotlin(rel: str, raw: str) -> list[str]:
    found = []
    core = rel.startswith("android/core/src/main/")
    for match in IMPORT_KT.finditer(raw):
        name, at = match.group(1), f"{rel}:{line_of(raw, match.start())}"
        if core and name.startswith(("android.", "androidx.", "ximora.app")):
            found.append(f"{at}: core is plain Kotlin and doesn't know Android ({name})")
        if rel.startswith("android/app/src/main/") and name.startswith("okhttp3.") and not rel.endswith(ARTIFACT_FRAME):
            found.append(f"{at}: screens don't call the network, core does ({name})")
    return found


def check_brand(rel: str, raw: str) -> list[str]:
    match = BRAND.search(raw)
    return [f"{rel}:{line_of(raw, match.start())}: a brand's name belongs in brands/, not in code"] if match else []


def check_project(root: Path) -> list[str]:
    found = []
    for folder in ("web/src", "web/test", "backend"):
        for rel, text in files(root, folder, TS):
            found += check_ts(rel, text)
            if folder != "web/test" and "/test/" not in f"/{rel}":
                found += check_brand(rel, text)
    for rel, text in files(root, "android", (".kt",)):
        found += check_kotlin(rel, text)
        if "/src/main/" in rel:
            found += check_brand(rel, text)
    return found


def git(root: Path, *args: str) -> str:
    done = subprocess.run(["git", *args], cwd=root, capture_output=True, text=True)
    if done.returncode:
        sys.exit(f"git {' '.join(args)} failed: {done.stderr.strip()}")
    return done.stdout.strip()


def line_for(root: Path, branch: str) -> tuple[list[str], list[str]]:
    """The modules and sides that docs/features.md gives this branch."""
    for line in (root / "docs/features.md").read_text(encoding="utf-8").splitlines():
        if f"`{branch}`" in line:
            module = re.search(r"Module:\s*([\w, ]+)", line)
            sides = re.search(r"Sides:\s*([\w, ]+)", line)
            return (re.findall(r"\w+", module[1]) if module else []), (re.findall(r"\w+", sides[1]) if sides else [])
    return [], []


def own(module: str) -> re.Pattern[str]:
    m = re.escape(module)
    return re.compile(rf"(?:web/src/(?:ui|engine)|web/test|android/(?:core|app)/src/\w+/kotlin(?:/ximora/(?:core|app))?"
                      rf"|backend/(?:src|test)|vps)/{m}(?:[A-Z./_-]|$)", re.I)


def check_branch(root: Path, base: str, branch: str | None = None) -> tuple[list[str], list[str]]:
    """Return (broken rules, files outside the feature's module or sides)."""
    branch = branch or git(root, "branch", "--show-current")
    if not branch:
        sys.exit("No branch checked out. In CI, pass --branch with the name of the pull request's branch.")
    changed = git(root, "diff", "--name-only", f"{base}...HEAD").splitlines()
    if branch.startswith("ui/"):
        return [f"{f}: a ui/ branch changes the look only" for f in changed if f.startswith(NOT_LOOK)], []
    if re.fullmatch(r"fix/gate-g\d+", branch):
        return [f"{f}: a gate branch changes docs/features.md only" for f in changed if f != "docs/features.md"], []
    if not branch.startswith("feature/"):
        return [], []
    modules, sides = line_for(root, branch)
    if not modules or not sides:
        return [f"{branch}: no line with this branch, a module and sides in docs/features.md"], []
    mine = [own(m) for m in modules]
    allowed = tuple(p for s in sides for p in SIDES.get(s, ()))
    outside = []
    for f in changed:
        side = next((s for s, folders in SIDES.items() if f.startswith(folders)), None)
        if side in {"web", "android", "backend", "vps"} and not f.startswith(allowed):
            outside.append(f"{f} (side '{side}' isn't on the line)")
        elif not f.startswith(SHARED_OK) and not any(p.match(f) for p in mine):
            outside.append(f)
    return [], outside


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base", help="branch to compare with, usually origin/dev")
    parser.add_argument("--branch", help="name of the branch, for CI where none is checked out")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    options = parser.parse_args()

    broken = check_project(options.root)
    outside: list[str] = []
    if options.base:
        more, outside = check_branch(options.root, options.base, options.branch)
        broken += more
    for line in broken:
        print("BROKEN ", line)
    for line in outside:
        print("OUTSIDE", line, "needs a reason in the plan")
    print(f"{len(broken)} broken, {len(outside)} outside the module")
    return 1 if broken else 0


if __name__ == "__main__":
    sys.exit(main())
