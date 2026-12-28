"""Upload the reviewed player JAR to the Exiles Plus CurseForge project."""
import json
import os
from pathlib import Path
import subprocess

from modrinth import artifact, require


def metadata(release):
    loader, = release["loaders"]
    return {
        "displayName": release["name"],
        "releaseType": release["version_type"],
        "gameVersionNames": ["Client", loader.title(), *release["game_versions"]],
        "changelogType": "markdown",
        "changelog": release["changelog"],
        "relations": {"projects": [{"slug": "fabric-api", "type": "requiredDependency"}] if loader == "fabric" else []},
    }


def main():
    jar, release, digest = artifact(Path("gradle.properties").read_text(), os.environ.get("RELEASE_LOADER", "fabric"))
    require(digest == os.environ["EXPECTED_SHA512"], "Release digest mismatch")
    token = os.environ["CURSEFORGE_TOKEN"]
    require(token and not any(c.isspace() for c in token), "Invalid upload credential")
    response = subprocess.run([
        "curl", "--silent", "--show-error", "--fail", "--max-time", "120",
        "--header", "@-", "--form-string", "metadata=" + json.dumps(metadata(release)),
        "--form", f"file=@{jar};type=application/java-archive",
        "https://minecraft.curseforge.com/api/projects/1910773/upload-file",
    ], input="X-Api-Token: " + token + "\n", text=True, capture_output=True)
    require(response.returncode == 0, f"Upload failed ({response.returncode}). Check CurseForge Files before retrying.")
    file_id = json.loads(response.stdout)["id"]
    require(type(file_id) is int and file_id > 0, "Missing CurseForge file ID")
    print(f"Submitted {jar.name} as CurseForge file {file_id}")


if __name__ == "__main__":
    main()
