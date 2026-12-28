import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import modrinth


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(directory.name)
        self.source = "minecraft_version=26.4\nmod_version=0.2.1"
        Path("releases").mkdir()
        Path("releases/0.2.1.md").write_text("Improved navigation.")
        self.jar = Path("build/public-release/exiles-plus-0.2.1.jar")
        self.jar.parent.mkdir(parents=True)
        with ZipFile(self.jar, "w") as archive:
            archive.writestr("fabric.mod.json", """{
                "id":"exiles_plus", "version":"0.2.1", "environment":"client",
                "depends":{"minecraft":["26.4","26.4.1"],"fabricloader":"*","fabric-api":"*"}
            }""")

    def test_gate(self):
        for current in [(0, 2, 1), (0, 3, 0), (1, 0, 0)]:
            self.assertTrue(modrinth.eligible((0, 2, 0), current))
        self.assertFalse(modrinth.eligible((0, 2, 0), (0, 2, 0)))
        with self.assertRaises(SystemExit):
            modrinth.eligible((0, 2, 0), (0, 1, 9))

    def test_manual_gate_requires_current_main_version_and_commit(self):
        sha = "a" * 40
        Path("event.json").write_text(modrinth.json.dumps({"inputs": {"version": "0.2.1", "commit": sha}}))
        with patch.dict(os.environ, GITHUB_EVENT_NAME="workflow_dispatch", GITHUB_EVENT_PATH="event.json",
                        GITHUB_REF="refs/heads/main", GITHUB_SHA=sha, GITHUB_OUTPUT="job-output"):
            modrinth.gate(self.source)
            self.assertEqual(Path("job-output").read_text(), "release=true\n")
            with patch.dict(os.environ, GITHUB_REF="refs/heads/dev"), self.assertRaises(SystemExit):
                modrinth.gate(self.source)
            with patch.dict(os.environ, GITHUB_SHA="b" * 40), self.assertRaises(SystemExit):
                modrinth.gate(self.source)
            with self.assertRaises(SystemExit):
                modrinth.gate("mod_version=0.2.2")

    def test_prerelease_order(self):
        versions = ["1.0.0-alpha.2", "1.0.0-alpha.10", "1.0.0-beta.1", "1.0.0-rc.1", "1.0.0"]
        parsed = [modrinth.version("mod_version=" + value) for value in versions]
        self.assertEqual(parsed, sorted(parsed))
        self.assertEqual(modrinth.version("mod_version=1.0.0+build"), parsed[-1])
        with self.assertRaises(SystemExit):
            modrinth.version("mod_version=1.0.0-alpha.01")

    def test_multiple_files(self):
        self.jar.with_suffix(".zip").touch()
        with self.assertRaises(SystemExit):
            modrinth.artifact(self.source)

    def test_production_matches_reviewed_tree_and_bytes(self):
        sha, head = "a" * 40, "b" * 40
        digest = modrinth.hashlib.sha256(self.jar.read_bytes()).hexdigest()
        repo = {"full_name": "jeremydevv/mc-exiles-plus"}
        pr = {"number": 9, "base": {"ref": "main", "repo": repo}, "merge_commit_sha": sha,
              "merged_at": "today", "merged": True, "merged_by": {"id": modrinth.OWNER_ID},
              "head": {"ref": "dev", "repo": repo, "sha": head},
              "body": f"Tested commit: {head}\nPlayer JAR SHA-256: {digest}"}
        table = {f"commits/{sha}/pulls?per_page=100": [pr], "pulls/9": pr,
                 f"git/commits/{sha}": {"tree": {"sha": "same"}}, f"git/commits/{head}": {"tree": {"sha": "same"}}}
        with patch.dict(os.environ, GITHUB_SHA=sha), patch("modrinth.github", side_effect=table.__getitem__):
            modrinth.confirm_accepted_jar(self.jar)
            with patch.dict(pr, merged_by={"id": 1}), self.assertRaisesRegex(SystemExit, "owner's GitHub merge"):
                modrinth.confirm_accepted_jar(self.jar)
            with patch.dict(pr["head"], ref="feature/unreviewed"), self.assertRaisesRegex(SystemExit, "dev branch"):
                modrinth.confirm_accepted_jar(self.jar)
            with patch.dict(pr["head"], repo={"full_name": "fork/repo"}), self.assertRaisesRegex(SystemExit, "dev branch"):
                modrinth.confirm_accepted_jar(self.jar)
            with patch.dict(pr, body=pr["body"].replace(head, sha)), self.assertRaisesRegex(SystemExit, "different head"):
                modrinth.confirm_accepted_jar(self.jar)
            self.jar.write_bytes(b"different")
            with self.assertRaisesRegex(SystemExit, "artifact the owner accepted"):
                modrinth.confirm_accepted_jar(self.jar)
            table[f"git/commits/{head}"]["tree"]["sha"] = "changed"
            with self.assertRaisesRegex(SystemExit, "tree differs"):
                modrinth.confirm_accepted_jar(self.jar)

    def test_publish_retry_and_conflict(self):
        jar, metadata, digest = modrinth.artifact(self.source)
        self.assertEqual(metadata["name"], "Exiles+ 0.2.1 (Fabric)")
        project = dict(id="nCnT51Bp", title="Exiles+", project_type="mod")
        remote = dict(metadata, project_id=project["id"],
                      files=[dict(primary=True, hashes=dict(sha512=digest))])
        with patch.dict(os.environ, EXPECTED_SHA512=digest, MODRINTH_PROJECT_ID=project["id"],
                        MODRINTH_TOKEN="mock", MODRINTH_USER_AGENT="mock"), patch(
                "modrinth.request", side_effect=[project, [], remote, project, [remote],
                                                project, [dict(remote, changelog="Changed")]]) as request:
            modrinth.publish(jar, metadata, digest)
            modrinth.publish(jar, metadata, digest)
            with self.assertRaises(SystemExit):
                modrinth.publish(jar, metadata, digest)
            posts = [call for call in request.call_args_list if call.args[0] == "version"]
            self.assertEqual(len(posts), 1)
            self.assertIn(jar.read_bytes(), posts[0].args[1])
            self.assertIn(b'"game_versions": ["26.4", "26.4.1"]', posts[0].args[1])


if __name__ == "__main__":
    unittest.main()
