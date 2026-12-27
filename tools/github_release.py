"""Publish a verified player JAR after the production workflow's approval checks."""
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


def publish(jar, metadata, digest):
    sha = os.environ["GITHUB_SHA"]
    require(re.fullmatch("[a-f0-9]{40}", sha), "Expected production commit")
    data = jar.read_bytes()
    require(digest == os.environ["EXPECTED_SHA512"] == hashlib.sha512(data).hexdigest(),
            "Artifact digest mismatch")
    expected = "sha256:" + hashlib.sha256(data).hexdigest()
    tag = "v" + metadata["version_number"]
    stable = metadata["version_type"] == "release"
    fields = dict(tag_name=tag, target_commitish=sha, name=metadata["name"],
                  body=metadata["changelog"], prerelease=not stable)

    def verify_release(release, allow_empty=False):
        require(all(release[key] == value for key, value in fields.items()),
                "Conflicting GitHub release metadata")
        assets = release["assets"]
        if allow_empty and release["draft"] and not assets:
            return
        require(len(assets) == 1, "Expected exactly one GitHub asset")
        asset = assets[0]
        require(asset["name"] == jar.name and asset["state"] == "uploaded"
                and asset["size"] == len(data) and asset["digest"] == expected,
                "GitHub asset mismatch")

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
        verify_release(release, allow_empty=True)
        require(tagged or release["draft"], "Published release missing tag")
    if not tagged:
        api("git/refs", dict(ref="refs/tags/" + tag, sha=sha))
    if not release:
        release = api("releases", dict(fields, draft=True))
        verify_release(release, allow_empty=True)
        require(release["draft"], "Expected draft release")
    route = "releases/" + str(release["id"])
    if not release["assets"]:
        subprocess.run(["gh", "release", "upload", tag, str(jar),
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
    publish(*artifact(Path("gradle.properties").read_text()))
