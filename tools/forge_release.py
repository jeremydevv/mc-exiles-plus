"""Decide whether a reviewed production promotion introduces a new Forge version."""
import os
from pathlib import Path
import re
import subprocess
import sys

from modrinth import artifact, confirm_accepted_jar, eligible, output, publish, require, version


def gate(source):
    before = os.environ["BEFORE"]
    require(re.fullmatch(r"[a-f0-9]{40}", before) and before != "0" * 40, "Expected a production push")
    old_tree = subprocess.check_output(["git", "ls-tree", before, "forge/build.gradle"], text=True)
    previous = subprocess.check_output(["git", "show", before + ":gradle.properties"], text=True)
    if not eligible(version(previous), version(source)) and old_tree:
        output("release", "false")
        return
    jar, _, digest = artifact(source, "forge")
    require(digest == os.environ["EXPECTED_SHA512"], "Unverified Forge JAR")
    confirm_accepted_jar(jar, "forge")
    output("release", "true")


if __name__ == "__main__":
    source = Path("gradle.properties").read_text()
    if sys.argv[1:] == ["gate"]:
        gate(source)
    elif sys.argv[1:] == ["publish"]:
        publish(*artifact(source, "forge"))
    else:
        raise SystemExit("Expected gate or publish")
