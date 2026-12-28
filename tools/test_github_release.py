import hashlib
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import github_release


class Publication(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.jar = Path(folder.name, "exiles-plus-1.2.3.jar")
        self.jar.write_bytes(b"player")
        self.digest = hashlib.sha512(b"player").hexdigest()
        self.forge = Path(folder.name, "exiles-plus-forge-1.2.3.jar")
        self.forge.write_bytes(b"forge")
        self.forge_digest = hashlib.sha512(b"forge").hexdigest()
        self.sha = "a" * 40
        self.tags, self.releases, self.latest = [], [], None
        self.calls = []
        for mock in [
            patch.dict(os.environ, GITHUB_SHA=self.sha, EXPECTED_SHA512=self.digest,
                       GITHUB_REPOSITORY="owner/repo", EXPECTED_FORGE_SHA512=self.forge_digest),
            patch.object(github_release, "api", self.api),
            patch.object(github_release.subprocess, "run", self.upload),
        ]:
            mock.start()
            self.addCleanup(mock.stop)

    def api(self, route, payload=None, method="POST"):
        if payload is None:
            return {"tags": [self.tags], "releases": [self.releases],
                    "releases/latest": self.latest}[route]
        self.calls.append(route)
        if route == "git/refs":
            self.tags.append(dict(name=payload["ref"].split("/")[-1],
                                  commit=dict(sha=payload["sha"])))
        elif route == "releases":
            self.releases.append(dict(payload, id=1, assets=[]))
        else:
            self.releases[0].update(payload)
            if payload["make_latest"] == "true":
                self.latest = self.releases[0]
        return self.releases[0] if self.releases else {}

    def upload(self, args, check):
        self.calls.append("upload")
        self.assertEqual(args[3], "v1.2.3")
        self.assertNotIn("--clobber", args)
        for filename in args[4:args.index("--repo")]:
            jar = Path(filename)
            self.assertIn(jar, (self.jar, self.forge))
            data = jar.read_bytes()
            self.releases[0]["assets"].append(dict(name=jar.name, size=len(data), state="uploaded",
                digest="sha256:" + hashlib.sha256(data).hexdigest()))

    def publish(self, forge_changes="- Changes"):
        metadata = dict(name="Exiles+ 1.2.3 (Fabric)", version_number="1.2.3", version_type="release",
                        game_versions=["26.4", "26.4.1"],
                        changelog="## Exiles+ 1.2.3 for Fabric\n\n- Changes\n\n### Installation\n\nFabric only")
        forge = dict(metadata, loaders=["forge"], name="Exiles+ 1.2.3 (Forge)",
                     changelog=f"## Exiles+ 1.2.3 for Minecraft Forge\n\n{forge_changes}\n\n### Installation\n\nForge only")
        github_release.publish((self.jar, dict(metadata, loaders=["fabric"]), self.digest),
                               (self.forge, forge, self.forge_digest))

    def test_different_change_lists_are_rejected_before_tagging(self):
        with self.assertRaisesRegex(SystemExit, "change lists differ"):
            self.publish("- Different")
        self.assertEqual(self.calls, [])
        with self.assertRaisesRegex(SystemExit, "Missing release notes"):
            self.publish("")
        self.assertEqual(self.calls, [])

    def test_resume_partial_draft(self):
        self.publish()
        self.releases[0]["draft"] = True
        self.releases[0]["assets"].pop()
        self.calls.clear()
        self.publish()
        self.assertEqual(self.calls, ["upload", "releases/1"])
        self.assertEqual({a["name"] for a in self.latest["assets"]}, {self.jar.name, self.forge.name})

    def test_incomplete_published_release_is_not_changed(self):
        self.publish()
        self.releases[0]["assets"].pop()
        self.calls.clear()
        with self.assertRaisesRegex(SystemExit, "Incomplete"):
            self.publish()
        self.assertEqual(self.calls, [])

    def test_wrong_forge_bytes(self):
        self.forge.write_bytes(b"changed")
        with self.assertRaisesRegex(SystemExit, "digest"):
            self.publish()
        self.assertEqual(self.calls, [])

    def test_unexpected_and_duplicate_assets(self):
        self.publish()
        assets = self.releases[0]["assets"]
        self.calls.clear()
        for extra in (assets[0], dict(assets[0], name="wrong.jar")):
            assets.append(extra)
            with self.assertRaisesRegex(SystemExit, "Unexpected"):
                self.publish()
            assets.pop()
        self.assertEqual(self.calls, [])

    def test_retry(self):
        self.publish()
        self.publish()
        self.assertEqual(self.calls, ["git/refs", "releases", "upload", "releases/1"])
        self.assertFalse(self.latest["draft"])
        self.assertEqual(self.latest["name"], "Exiles+ 1.2.3")
        self.assertEqual(len(self.latest["assets"]), 2)
        for jar in (self.jar, self.forge):
            self.assertIn(jar.name, self.latest["body"])
        self.assertEqual(1, self.latest["body"].count("### Installation"))
        self.assertNotIn("Fabric only", self.latest["body"])
        self.assertNotIn("for Fabric", self.latest["body"])

    def test_resume_draft(self):
        self.publish()
        self.releases[0]["draft"] = True
        self.calls.clear()
        self.publish()
        self.assertEqual(self.calls, ["releases/1"])

    def test_conflicts(self):
        self.publish()
        self.calls.clear()
        for item, key, value in [
            (self.tags[0]["commit"], "sha", "b" * 40),
            (self.releases[0], "target_commitish", "main"),
            (self.releases[0]["assets"][0], "digest", None),
            (self.releases[0]["assets"][0], "size", 7),
            (self.tags[0], "name", "v1.3.0"),
            (self.tags[0], "name", "v1.2.3+other"),
        ]:
            old = item[key]
            item[key] = value
            with self.assertRaises(SystemExit):
                self.publish()
            item[key] = old
        self.assertEqual(self.calls, [])

    def test_modified_jar(self):
        self.jar.write_bytes(b"changed")
        with self.assertRaises(SystemExit):
            self.publish()
        self.assertEqual(self.calls, [])


if __name__ == "__main__":
    unittest.main()
