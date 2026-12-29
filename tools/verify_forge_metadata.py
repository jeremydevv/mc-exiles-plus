"""Check the runtime requirements and project identity in the staged Forge player JAR."""
from pathlib import Path
import sys
import tomllib
from zipfile import ZipFile

from modrinth import property_value, require


def verify(jar, version):
    with ZipFile(jar) as archive:
        meta = tomllib.loads(archive.read("META-INF/mods.toml").decode())
        mod, = meta["mods"]
        require(mod["modId"] == "exiles_plus" and mod["version"] == version
                and mod["logoFile"] in archive.namelist(), "Unexpected Forge player identity")
    require(meta["modLoader"] == "javafml" and meta["clientSideOnly"] is True
            and meta["features"]["exiles_plus"]["javaVersion"] == "[25,)", "Expected a Java 25+ client mod")
    deps = meta["dependencies"]["exiles_plus"]
    required = [(d["modId"], d["versionRange"]) for d in deps if d["mandatory"] and d["side"] == "CLIENT"]
    require(sorted(required) == [("forge", "[67.0.8,68),[68.0.2,69)"), ("minecraft", "[26.4,26.4.1]")],
            "Unexpected Forge client dependencies")


if __name__ == "__main__":
    jar, = sys.argv[1:]
    verify(jar, property_value(Path("gradle.properties").read_text(), "mod_version"))
