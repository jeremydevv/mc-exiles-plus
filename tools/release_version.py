"""Prepare stable releases from reviewed player-facing change notes."""
from pathlib import Path
import re
import subprocess
import sys

from modrinth import eligible, property_value, require, version

KINDS = ("patch", "minor", "major")
PROPERTIES = Path("gradle.properties")
CHANGES = Path("releases/changes")
NEXT_PATCH = Path("releases/next-patch")


def git(*args):
    return subprocess.check_output(["git", *args], text=True)


def changes(paths, read):
    entries = []
    for path in sorted(paths):
        match = re.fullmatch(r"releases/changes/([1-9][0-9]*)\.(patch|minor|major)\.md", str(path))
        require(match, f"Invalid change note name: {path}")
        note = read(path).strip()
        require(10 <= len(note) <= 500 and len(note.splitlines()) == 1, f"Expected one player-facing sentence: {path}")
        entries.append((match[2], note))
    return entries


def next_version(source, entries, target=None):
    major, minor, patch, stable, _ = version(source)
    require(stable and entries, "Stable release preparation needs a stable base and change notes")
    kind = max((kind for kind, _ in entries), key=KINDS.index)
    if target is not None:
        require(kind == "patch", "A requested patch requires patch-only change notes")
        match = re.fullmatch(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\n?", target)
        require(match, "Expected a stable version in releases/next-patch")
        requested = tuple(map(int, match.groups()))
        require(requested[:2] == (major, minor) and requested[2] > patch,
                "Requested patch must advance the current major and minor series")
        return target.rstrip("\n")
    if kind == "major":
        return f"{major + 1}.0.0"
    if kind == "minor":
        return f"{major}.{minor + 1}.0"
    return f"{major}.{minor}.{patch + 1}"


def notes(number, entries):
    sections = []
    for kind, title in [("major", "Breaking changes"), ("minor", "What's new"), ("patch", "Fixes")]:
        lines = [f"- {note}" for category, note in entries if category == kind]
        if lines:
            sections.append(f"### {title}\n\n" + "\n".join(lines))
    body = "\n\n".join(sections)
    install = {
        "": "Use Fabric Loader 0.20.1 or later and the matching Fabric API on Minecraft Java 26.4 or 26.4.1.",
        "forge": "Requires Java 25 or newer. Use Forge 67.0.8 on Minecraft 26.4 or Forge 68.0.2 on 26.4.1. No additional mods are required.",
    }
    return {
        Path("releases") / folder / f"{number}.md": (
            f"## Exiles+ {number} for {loader}\n\n{body}\n\n### Installation\n\n"
            f"{install[folder]} Install only one edition of Exiles+ per client profile.\n"
        )
        for folder, loader in [("", "Fabric"), ("forge", "Minecraft Forge")]
    }


def prepare():
    paths = list(CHANGES.glob("*"))
    entries = changes(paths, Path.read_text)
    if not entries:
        return
    source = PROPERTIES.read_text()
    target = NEXT_PATCH.read_text() if NEXT_PATCH.exists() else None
    number = next_version(source, entries, target)
    files = notes(number, entries)
    require(not any(p.exists() for p in files), "Release notes already exist")
    for p, content in files.items():
        p.write_text(content)
    PROPERTIES.write_text(source.replace("mod_version=" + property_value(source, "mod_version"), "mod_version=" + number))
    for p in paths:
        p.unlink()
    if target is not None:
        NEXT_PATCH.unlink()
    print(number)


def check(base, branch):
    before = git("show", f"{base}:gradle.properties")
    after = PROPERTIES.read_text()
    paths = git("diff", "--name-only", base, "HEAD").splitlines()
    entries = changes(CHANGES.glob("*"), Path.read_text)
    if branch == "main":
        require(not NEXT_PATCH.exists(), "Consume releases/next-patch before promoting to main")
        require(not entries, "Merge the prepared version PR into dev before promoting it to main")
    if eligible(version(before), version(after)):
        number = property_value(after, "mod_version")
        if branch == "dev" and version(before)[3] and version(after)[3]:
            previous = git("ls-tree", "-r", "--name-only", base, str(CHANGES)).splitlines()
            pending = changes(previous, lambda p: git("show", f"{base}:{p}"))
            target = None
            if git("ls-tree", "--name-only", base, str(NEXT_PATCH)):
                target = git("show", f"{base}:{NEXT_PATCH}")
            require(not NEXT_PATCH.exists(), "Consume releases/next-patch in the prepared release")
            require(not entries and number == next_version(before, pending, target),
                    "Refresh the release candidate from dev")
            for p, content in notes(number, pending).items():
                require(p.read_text() == content, f"Release notes differ from reviewed changes in {p}")
        for p in notes(number, []):
            require(p.is_file() and len(p.read_text().strip()) >= 10, f"Missing release notes: {p}")
    else:
        require(property_value(before, "mod_version") == property_value(after, "mod_version"),
                "Build metadata alone cannot create a release")
        if branch == "dev" and NEXT_PATCH.exists():
            next_version(after, entries, NEXT_PATCH.read_text())
        if branch == "dev" and any(p.startswith(("src/client/", "src/main/", "forge/src/")) for p in paths):
            added = git("diff", "--name-only", "--diff-filter=A", base, "HEAD", "--", str(CHANGES))
            require(added.strip(), "Add a player-facing change note for this feature or fix")


if __name__ == "__main__":
    if sys.argv[1:] == ["prepare"]:
        prepare()
    elif len(sys.argv) == 4 and sys.argv[1] == "check":
        check(*sys.argv[2:])
    else:
        raise SystemExit("Expected prepare or check BASE BRANCH")
