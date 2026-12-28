"""Publish only the verified player artifact from a reviewed main push."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import urllib.request
from zipfile import ZipFile


REPO = "jeremydevv/mc-exiles-plus"
OWNER_ID = 194394267


def github(path):
    result = subprocess.check_output(["gh", "api", f"repos/{REPO}/{path}"], text=True)
    return json.loads(result)


def require(condition, reason):
    if not condition:
        raise SystemExit(reason)


def property_value(source, key):
    values = re.findall(rf"^{key}=([^\s]+)$", source, re.M)
    require(len(values) == 1, f"Missing or ambiguous {key}")
    return values[0]


def version(source):
    value = property_value(source, "mod_version")
    # Use SemVer precedence. Build metadata identifies a file, but cannot advance its release.
    match = re.fullmatch(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
                         r"(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?"
                         r"(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?", value)
    require(match, "Invalid semantic version")
    pre = (match[4] or "").split(".") if match[4] else []
    require(not any(part.isdigit() and len(part) > 1 and part.startswith("0") for part in pre),
            "Invalid numeric prerelease identifier")
    identifiers = tuple((0, int(part)) if part.isdigit() else (1, part) for part in pre)
    return (*map(int, match.group(1, 2, 3)), not pre, identifiers)


def eligible(previous, current):
    if previous == current:
        return False
    require(current > previous, "Version regression")
    return True


def output(key, value):
    with open(os.environ["GITHUB_OUTPUT"], "a") as stream:
        print(f"{key}={value}", file=stream)


def gate(source):
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
    if os.environ.get("GITHUB_EVENT_NAME") == "workflow_dispatch":
        inputs = event["inputs"]
        require(os.environ.get("GITHUB_REF") == "refs/heads/main"
                and inputs["commit"] == os.environ["GITHUB_SHA"]
                and re.fullmatch("[0-9a-f]{40}", inputs["commit"])
                and inputs["version"] == property_value(source, "mod_version"),
                "Dispatch must match the exact main commit and mod version")
        # verify still requires the owner's merged dev promotion, tree and JAR digest.
        output("release", "true")
        return
    before = event["before"]
    require(event["ref"] == "refs/heads/main" and not event["forced"]
            and re.fullmatch("[0-9a-f]{40}", before), "Expected a normal main push")
    previous = subprocess.check_output(["git", "show", before + ":gradle.properties"], text=True)
    output("release", str(eligible(version(previous), version(source))).lower())


def artifact(source, loader="fabric"):
    require(loader in ("fabric", "forge"), "Unknown loader")
    number = property_value(source, "mod_version")
    parsed = version(source)
    channel = "release" if parsed[3] else ("alpha" if parsed[4][0][1] == "alpha" else "beta")
    game = property_value(source, "minecraft_version")
    require(game == "26.4", "Expected Minecraft 26.4 baseline")
    supported = ["26.4", "26.4.1"]
    notes_dir = Path("releases") if loader == "fabric" else Path("releases/forge")
    notes = (notes_dir / (number + ".md")).read_text().strip()
    require(10 <= len(notes) <= 65536 and not re.search(
        r"(?i)\b(?:todo|tbd|placeholder)\b|mrp_|github_pat_|/Users/|/home/|localhost|[\w.+-]+@[\w.-]+", notes
    ), "Review release notes")
    root = Path(".") if loader == "fabric" else Path("forge")
    files = list((root / "build/public-release").iterdir())
    require(len(files) == 1, "Expected exactly one staged artifact")
    jar = files[0]
    require(jar.is_file() and not jar.is_symlink() and re.fullmatch(
        ("exiles-plus-" if loader == "fabric" else "exiles-plus-forge-") + re.escape(number) + r"\.jar", jar.name
    ), "Invalid staged filename")
    with ZipFile(jar) as archive:
        if loader == "fabric":
            mod = json.loads(archive.read("fabric.mod.json"))
            require(mod["id"] == "exiles_plus" and mod["version"] == number
                    and mod["environment"] == "client" and mod["depends"]["minecraft"] == supported
                    and "fabricloader" in mod["depends"] and "fabric-api" in mod["depends"],
                    "Unexpected Fabric metadata")
        else:
            import tomllib
            mod = tomllib.loads(archive.read("META-INF/mods.toml").decode())
            require(mod["modLoader"] == "javafml" and mod["clientSideOnly"] is True
                    and len(mod["mods"]) == 1 and mod["mods"][0]["modId"] == "exiles_plus"
                    and mod["mods"][0]["version"] == number and "fabric.mod.json" not in archive.namelist(),
                    "Unexpected Forge metadata")
    metadata = dict(name=f"Exiles+ {number}", version_number=number, changelog=notes,
                    game_versions=supported, loaders=[loader], version_type=channel,
                    status="listed", featured=False, dependencies=[dict(project_id="P7dR8mSH", dependency_type="required")],
                    file_parts=["jar"], primary_file="jar")
    if loader == "forge":
        metadata.update(name=f"Exiles+ {number} (Forge)", dependencies=[])
    return jar, metadata, hashlib.sha512(jar.read_bytes()).hexdigest()


def confirm_accepted_jar(jar, loader="fabric"):
    sha = os.environ["GITHUB_SHA"]
    require(re.fullmatch("[0-9a-f]{40}", sha), "Expected production commit")
    promotions = [pr for pr in github(f"commits/{sha}/pulls?per_page=100")
                  if pr["base"]["ref"] == "main" and pr["merge_commit_sha"] == sha and pr["merged_at"]]
    require(len(promotions) == 1, "Expected one merged production PR")
    pr = github("pulls/" + str(promotions[0]["number"]))
    require(pr["merged"] and pr["merge_commit_sha"] == sha
            and (pr["merged_by"] or {}).get("id") == OWNER_ID, "Expected the repository owner's GitHub merge")
    head = pr["head"]["sha"]
    require(pr["head"]["ref"] == "dev" and pr["base"]["ref"] == "main"
            and all((pr[side]["repo"] or {}).get("full_name") == REPO for side in ("head", "base")),
            "Production accepts only promotions from this repository's dev branch")
    require(github(f"git/commits/{sha}")["tree"]["sha"] == github(f"git/commits/{head}")["tree"]["sha"],
            "Production tree differs from reviewed dev")
    body = (pr["body"] or "").replace("\r", "")
    require(re.findall(r"^Tested commit: ([a-f0-9]{40})[ \t]*$", body, re.M) == [head],
            "PR staging evidence is for a different head")
    field = "Forge JAR" if loader == "forge" else "Player JAR"
    expected = re.findall("^" + field + r" SHA-256: ([a-f0-9]{64})[ \t]*$", body, re.M)
    require(expected == [hashlib.sha256(jar.read_bytes()).hexdigest()],
            "Staged JAR differs from the artifact the owner accepted")


def request(route, body=None, boundary=None):
    headers = {"User-Agent": os.environ["MODRINTH_USER_AGENT"],
               "Authorization": os.environ["MODRINTH_TOKEN"]}
    if body is not None:
        headers["Content-Type"] = "multipart/form-data; boundary=" + boundary
    req = urllib.request.Request("https://api.modrinth.com/v2/" + route, body, headers)
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args):
            return None

    with urllib.request.build_opener(NoRedirect).open(req, timeout=60) as response:
        return json.load(response)


def check_match(remote, metadata, digest):
    files = remote["files"]
    require(remote["status"] == "listed" and all(remote[key] == metadata[key] for key in (
        "project_id", "version_number", "version_type", "changelog"
    )) and set(remote["game_versions"]) == set(metadata["game_versions"])
            and set(remote["loaders"]) == set(metadata["loaders"]) and len(files) == 1 and files[0]["primary"] and files[0]["hashes"]["sha512"] == digest,
        "Existing release differs. Inspect Modrinth before retrying.")


def publish(jar, metadata, digest):
    require(digest == os.environ["EXPECTED_SHA512"], "Artifact digest mismatch")
    project = os.environ["MODRINTH_PROJECT_ID"]
    require(re.fullmatch("[A-Za-z0-9]{8}", project) and os.environ["MODRINTH_TOKEN"]
            and os.environ["MODRINTH_USER_AGENT"], "Missing Modrinth environment configuration")
    metadata["project_id"] = project
    target = request("project/" + project)
    require(target["id"] == project and target["title"] == "Exiles+"
            and target["project_type"] == "mod", "Unexpected Modrinth project")
    versions = request("project/" + project + "/version")
    require(isinstance(versions, list), "Unexpected version list")
    matches = [item for item in versions if item["version_number"] == metadata["version_number"]
               and set(item["loaders"]).intersection(metadata["loaders"])]
    require(len(matches) <= 1, "Ambiguous existing version")
    if matches:
        check_match(matches[0], metadata, digest)
        print("Already published")
        return
    boundary = "exiles" + os.urandom(16).hex()
    prefix = f"--{boundary}\r\nContent-Disposition: form-data; name="
    body = (prefix + '"data"\r\n\r\n' + json.dumps(metadata) + "\r\n" + prefix
            + f'"jar"; filename="{jar.name}"\r\nContent-Type: application/java-archive\r\n\r\n').encode()
    body += jar.read_bytes() + f"\r\n--{boundary}--\r\n".encode()
    check_match(request("version", body, boundary), metadata, digest)
    print("Published", metadata["version_number"])


if __name__ == "__main__":
    source = Path("gradle.properties").read_text()
    if sys.argv[1:] == ["gate"]:
        gate(source)
    elif len(sys.argv) == 3 and sys.argv[1] == "preflight":
        base = sys.argv[2]
        require(re.fullmatch("[0-9a-f]{40}", base), "Expected base commit")
        previous = subprocess.check_output(["git", "show", base + ":gradle.properties"], text=True)
        if eligible(version(previous), version(source)):
            artifact(source)
    elif sys.argv[1:] == ["verify"]:
        jar, _, digest = artifact(source)
        confirm_accepted_jar(jar)
        forge, _, forge_digest = artifact(source, "forge")
        confirm_accepted_jar(forge, "forge")
        output("digest", digest)
        output("forge_digest", forge_digest)
    elif sys.argv[1:] == ["publish"]:
        publish(*artifact(source))
    else:
        raise SystemExit("Expected gate, verify or publish")
