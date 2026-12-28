"""Submit one verified player JAR to the Exiles Plus CurseForge project."""
import json
import os
from pathlib import Path
import subprocess

from modrinth import artifact, require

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


def metadata(release, versions):
    loader, = release["loaders"]
    require(loader in ("fabric", "forge"), "Unexpected loader")
    require(isinstance(versions, list), "Invalid CurseForge version catalog")
    ids = []
    for name in ["Client", loader.title(), *release["game_versions"]]:
        found = {v.get("id") for v in versions if isinstance(v, dict)
                 and v.get("name") == name and type(v.get("id")) is int and v["id"] > 0}
        require(len(found) == 1, f"Expected one CurseForge version ID for {name}")
        ids.append(found.pop())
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


def main():
    jar, release, digest = artifact(Path("gradle.properties").read_text(), os.environ.get("RELEASE_LOADER", "fabric"))
    require(digest == os.environ["EXPECTED_SHA512"], "Release digest mismatch")
    token = os.environ["CURSEFORGE_TOKEN"]
    require(token and token.isascii() and token.isprintable() and not any(c.isspace() for c in token),
            "Invalid upload credential")
    versions = request(token, "/game/versions")
    data = metadata(release, versions)
    print("Verified CurseForge version IDs:", *data["gameVersions"], flush=True)
    response = request(token, f"/projects/{PROJECT}/upload-file", jar=jar, data=data)
    file_id = response.get("id") if isinstance(response, dict) else None
    require(type(file_id) is int and file_id > 0, "Missing CurseForge file ID. Check Files before retrying.")
    print(f"Submitted {jar.name} as CurseForge file {file_id}")


if __name__ == "__main__":
    main()
