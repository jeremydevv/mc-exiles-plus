"""Submit one verified player JAR to the Exiles Plus CurseForge project."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

from modrinth import artifact, github, require

API = "https://minecraft.curseforge.com/api"
PROJECT = 1910773


def request(token, route, *, jar=None, data=None):
    # Keep credentials off the command line. Never follow redirects or print response
    # bodies, which may echo private request headers or include HTML from an intermediary.
    args = ["curl", "--disable", "--silent", "--max-time", "120", "--connect-timeout", "15",
            "--header", "@-", "--write-out", "\\n%{response_code}"]
    operation = "version lookup" if jar is None else "file upload"
    if jar is not None:
        args.extend(["--form-string", "metadata=" + json.dumps(data),
                     "--form", f"file=@{jar};type=application/java-archive"])
    args.append(API + route)
    response = subprocess.run(args, input=b"X-Api-Token: " + token.encode("ascii") + b"\n",
                              capture_output=True)
    failure = f"CurseForge {operation} failed"
    if jar is not None:
        failure += ". Check the project's Files tab before retrying"
    require(response.returncode == 0, f"{failure} (curl {response.returncode})")
    body, sep, code = response.stdout.rpartition(b"\n")
    require(sep and len(code) == 3 and code.isdigit(), f"{failure} (invalid HTTP response)")
    status = int(code)
    reasons = {400: "invalid file or metadata", 401: "check the author upload token",
               403: "check project upload access and moderation status", 404: "resource unavailable",
               409: "check for an existing file", 413: "file too large", 422: "check file and version metadata",
               429: "rate limit"}
    require(200 <= status < 300, f"{failure} (HTTP {status}, {reasons.get(status, 'request rejected')})")
    try:
        return json.loads(body)
    except (ValueError, UnicodeError):
        raise SystemExit(f"{failure} (invalid JSON, HTTP {status})") from None


def positive(value):
    return type(value) is int and value > 0


def category(item):
    value = item.get("gameVersionTypeID", item.get("gameVersionTypeId"))
    return value if positive(value) else None


def candidates(versions, name):
    rows = [v for v in versions if isinstance(v, dict) and positive(v.get("id"))]
    labels = {name}
    if re.fullmatch(r"[0-9]+(?:\.[0-9]+)+", name):
        labels.add("Minecraft " + name)
    return [v for v in rows if isinstance(v.get("name"), str) and v["name"].strip() in labels]


def minecraft_group(types):
    # Other project types reuse both release names. Resolve the group by its
    # Minecraft family, independently of the version labels and their order.
    require(isinstance(types, list), "Invalid CurseForge version types")
    matches = [row for row in types if isinstance(row, dict)
               and row.get("slug") == "minecraft-26-4"
               and row.get("name") in ("Minecraft 26.4", "26.4")]
    require(len(matches) == 1 and positive(matches[0].get("id")),
            "Expected one CurseForge Minecraft 26.4 group")
    return matches[0]["id"]


def version_ids(versions, names):
    result = []
    for name in names:
        ids = {v["id"] for v in candidates(versions, name)}
        require(len(ids) == 1, f"Expected one CurseForge version ID for {name}, found {len(ids)}")
        result.append(ids.pop())
    return result


def report_catalog(versions):
    # Restrict diagnostics to known public labels and numeric identifiers.
    for name in ("Client", "Fabric", "Forge", "26.4", "26.4.1"):
        matches = candidates(versions, name)
        values = [f"{row['id']} (group {category(row) or 'unknown'})" for row in matches[:10]]
        print(f"CurseForge {name}: {len(matches)} matches", *values, flush=True)


def metadata(release, versions, group, types=()):
    loader, = release["loaders"]
    require(loader in ("fabric", "forge"), "Unexpected loader")
    require(isinstance(versions, list), "Invalid CurseForge version catalog")
    ids = version_ids(versions, ["Client"]) + version_ids(versions, [loader.title()])
    require(positive(group), "Missing Minecraft version group")
    minecraft = [v for v in versions if isinstance(v, dict) and category(v) == group]
    ids.extend(version_ids(minecraft, release["game_versions"]))
    if loader == "forge":
        java_groups = {row["id"] for row in types if isinstance(row, dict) and positive(row.get("id"))
                       and row.get("name") in ("Java", "Java Versions", "Java Version")}
        java_ids = {row["id"] for row in candidates(versions, "Java 25")}
        java_ids.update(row["id"] for row in candidates(versions, "25") if category(row) in java_groups)
        require(len(java_ids) <= 1, "Ambiguous CurseForge Java 25 tag")
        if java_ids:
            ids.extend(java_ids)
        else:
            print("CurseForge has no Java 25 tag. See the Forge installation requirements in the changelog.")
    require(len(ids) == len(set(ids)), "Overlapping CurseForge version IDs")
    result = {
        "displayName": f"Exiles+ {release['version_number']} ({loader.title()})",
        "releaseType": release["version_type"],
        "gameVersions": ids,
        "changelogType": "markdown",
        "changelog": release["changelog"],
    }
    if loader == "fabric":
        result["relations"] = {"projects": [{"slug": "fabric-api", "type": "requiredDependency"}]}
    return result


def verify_recovery():
    """A manual submission must reproduce the two public release assets."""
    source = Path("gradle.properties").read_text()
    builds = [artifact(source, loader) for loader in ("fabric", "forge")]
    tag = "v" + builds[0][1]["version_number"]
    release = github("releases/tags/" + tag)
    target = github("git/ref/tags/" + tag)["object"]
    require(not release["draft"] and not release["prerelease"] and release["tag_name"] == tag
            and target["type"] == "commit" and target["sha"] == release["target_commitish"]
            and re.fullmatch("[a-f0-9]{40}", target["sha"]), "Expected a published stable release")
    subprocess.run(["git", "merge-base", "--is-ancestor", target["sha"], "HEAD"], check=True)
    assets = release["assets"]
    require(len(assets) == 2, "Expected two published JARs")
    for jar, details, _ in builds:
        data = jar.read_bytes()
        require("v" + details["version_number"] == tag and details["version_type"] == "release"
                and any(a["name"] == jar.name and a["state"] == "uploaded" and a["size"] == len(data)
                        and a["digest"] == "sha256:" + hashlib.sha256(data).hexdigest() for a in assets),
                "Reviewed build differs from its published GitHub asset")
        folder = "forge/" if details["loaders"] == ["forge"] else ""
        path = "releases/" + folder + details["version_number"] + ".md"
        subprocess.run(["git", "diff", "--exit-code", "--quiet", target["sha"], "HEAD", "--", path], check=True)
    print("Verified both public JARs and their tagged changelogs", tag)


def main():
    jar, release, digest = artifact(Path("gradle.properties").read_text(), os.environ.get("RELEASE_LOADER", "fabric"))
    require(digest == os.environ["EXPECTED_SHA512"], "Release digest mismatch")
    recovery = os.environ.get("CURSEFORGE_RECOVERY", "")
    if os.environ.get("GITHUB_EVENT_NAME") == "workflow_dispatch":
        require(recovery in ("check", *release["loaders"]), "Expected an explicit CurseForge recovery mode")
    else:
        require(not recovery, "Unexpected CurseForge recovery mode")
    token = os.environ["CURSEFORGE_TOKEN"]
    require(token and token.isascii() and token.isprintable() and not any(c.isspace() for c in token),
            "Invalid upload credential")
    types = request(token, "/game/version-types")
    group = minecraft_group(types)
    print("Verified Minecraft 26.4 group", group, flush=True)
    versions = request(token, "/game/versions")
    require(isinstance(versions, list), "Invalid CurseForge version catalog")
    report_catalog(versions)
    if recovery == "check":
        for loader in ("fabric", "forge"):
            info = metadata(dict(release, loaders=[loader]), versions, group, types)
            print(f"Verified {loader} tags", *info["gameVersions"])
        print("Read-only check complete. No file submitted.")
        return
    data = metadata(release, versions, group, types)
    print("Verified CurseForge version IDs:", *data["gameVersions"], flush=True)
    response = request(token, f"/projects/{PROJECT}/upload-file", jar=jar, data=data)
    file_id = response.get("id") if isinstance(response, dict) else None
    require(type(file_id) is int and file_id > 0, "Missing CurseForge file ID. Check Files before retrying.")
    print(f"Submitted {jar.name} as CurseForge file {file_id}")


if __name__ == "__main__":
    if sys.argv[1:] == ["verify-recovery"]:
        verify_recovery()
    elif not sys.argv[1:]:
        main()
    else:
        raise SystemExit("Unexpected arguments")
