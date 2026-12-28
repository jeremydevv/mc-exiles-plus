"""Publish both verified player JARs after the production workflow's approval checks."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

from modrinth import artifact, require, version


def api(route, payload=None, method="POST"):
    repo = os.environ["GITHUB_REPOSITORY"]
    require(re.fullmatch(r"[\w.-]+/[\w.-]+", repo, re.ASCII), "Invalid repository")
    args = ["gh", "api", "--hostname", "github.com", f"repos/{repo}/{route}"]
    if payload is not None:
        args.extend(["--method", method, "--input", "-"])
    elif route in ("tags", "releases"):
        args.extend(["--paginate", "--slurp"])
    result = subprocess.check_output(args, input=json.dumps(payload) if payload is not None else None,
                                     text=True)
    return json.loads(result)


def listing(route):
    return [item for page in api(route) for item in page]


def check_order(tags, releases, tag):
    current = version("mod_version=" + tag[1:])
    for name in [item["name"] for item in tags] + [item["tag_name"] for item in releases]:
        if name == tag or not re.match(r"^v?[0-9]+\.", name):
            continue
        require(version("mod_version=" + name.removeprefix("v")) < current,
                "Conflicting or later GitHub version")


def publish(fabric, forge):
    sha = os.environ["GITHUB_SHA"]
    require(re.fullmatch("[a-f0-9]{40}", sha), "Expected production commit")
    _, metadata, _ = fabric
    number = metadata["version_number"]
    tag = "v" + number
    stable = metadata["version_type"] == "release"
    expected = {}
    for (jar, details, digest), loader, variable in (
        (fabric, "fabric", "EXPECTED_SHA512"), (forge, "forge", "EXPECTED_FORGE_SHA512")
    ):
        require(details["loaders"] == [loader] and details["version_number"] == number
                and details["version_type"] == metadata["version_type"]
                and details["game_versions"] == metadata["game_versions"], "Mismatched release pair")
        data = jar.read_bytes()
        require(digest == os.environ[variable] == hashlib.sha512(data).hexdigest(), "Artifact digest mismatch")
        expected[jar.name] = (jar, len(data), "sha256:" + hashlib.sha256(data).hexdigest())
    require(len(expected) == 2, "Expected distinct Fabric and Forge files")

    def player_notes(details, loader):
        heading = f"## Exiles+ {number} for {loader}\n"
        notes, section, installation = details["changelog"].partition("\n### Installation\n")
        require(notes.startswith(heading) and section and installation.strip()
                and notes[len(heading):].strip(), "Missing release notes or installation instructions")
        return notes[len(heading):].strip()

    body = player_notes(metadata, "Fabric")
    require(body == player_notes(forge[1], "Minecraft Forge"), "Loader change lists differ")
    body += ("\n\n### Installation\n\nChoose **one** client JAR for Minecraft Java 26.4 or 26.4.1. "
             "Remove the previous Exiles+ JAR from your mods folder before updating.\n\n"
             f"- **Fabric** · `{fabric[0].name}` requires Fabric Loader 0.20.1 or later and the matching Fabric API.\n"
             f"- **Forge** · `{forge[0].name}` uses Forge 67.0.8 for 26.4 or 68.0.2 for 26.4.1.")
    fields = dict(tag_name=tag, target_commitish=sha, name=f"Exiles+ {number}", body=body, prerelease=not stable)

    def verify_release(release, allow_partial=False):
        require(all(release[key] == value for key, value in fields.items()), "Conflicting GitHub release metadata")
        seen = set()
        for asset in release["assets"]:
            name = asset["name"]
            require(name in expected and name not in seen, "Unexpected or duplicate GitHub asset")
            _, size, digest = expected[name]
            require(asset["state"] == "uploaded" and asset["size"] == size and asset["digest"] == digest,
                    "GitHub asset mismatch")
            seen.add(name)
        if not (allow_partial and release["draft"]):
            require(seen == set(expected), "Incomplete GitHub release")
        return seen

    def inspect():
        tags, releases = listing("tags"), listing("releases")
        check_order(tags, releases, tag)
        targets = [item["commit"]["sha"] for item in tags if item["name"] == tag]
        require(targets in ([], [sha]), "Conflicting GitHub tag target")
        matches = [item for item in releases if item["tag_name"] == tag]
        require(len(matches) <= 1, "Duplicate GitHub releases")
        return bool(targets), matches[0] if matches else None

    tagged, release = inspect()
    if release:
        verify_release(release, allow_partial=True)
        require(tagged or release["draft"], "Published release missing tag")
    if not tagged:
        api("git/refs", dict(ref="refs/tags/" + tag, sha=sha))
    if not release:
        release = api("releases", dict(fields, draft=True))
        verify_release(release, allow_partial=True)
        require(release["draft"], "Expected draft release")
    route = "releases/" + str(release["id"])
    uploaded = verify_release(release, allow_partial=True)
    missing = [str(jar) for name, (jar, _, _) in expected.items() if name not in uploaded]
    if missing:
        subprocess.run(["gh", "release", "upload", tag, *missing,
                        "--repo", "github.com/" + os.environ["GITHUB_REPOSITORY"]], check=True)
    tagged, remote = inspect()
    require(tagged and remote and remote["id"] == release["id"], "GitHub release changed")
    verify_release(remote)
    latest = None
    if stable and any(not item["draft"] and not item["prerelease"] for item in listing("releases")):
        latest = api("releases/latest")
        check_order([], [latest], tag)
    if remote["draft"]:
        remote = api(route, dict(draft=False, make_latest="true" if stable else "false"), "PATCH")
    elif stable and (not latest or latest["id"] != remote["id"]):
        remote = api(route, dict(make_latest="true"), "PATCH")
    verify_release(remote)
    require(not remote["draft"], "GitHub release still a draft")
    if stable:
        require(api("releases/latest")["id"] == remote["id"], "GitHub latest mismatch")


if __name__ == "__main__":
    source = Path("gradle.properties").read_text()
    publish(artifact(source), artifact(source, "forge"))
