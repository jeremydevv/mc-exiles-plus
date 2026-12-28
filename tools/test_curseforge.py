from contextlib import redirect_stdout
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import curseforge


@patch.dict(os.environ, GITHUB_EVENT_NAME="push", CURSEFORGE_RECOVERY="", RELEASE_LOADER="fabric")
class CurseForgeTest(unittest.TestCase):
    versions = [dict(name=name, id=i) for i, name in enumerate(
        ["Client", "Fabric", "Forge", "26.4", "26.4.1"], 1)]

    @staticmethod
    def release(loader):
        return dict(version_number="0.3.0", version_type="release", game_versions=["26.4", "26.4.1"],
                    loaders=[loader], changelog="Use the updated map.")

    def test_loader_metadata(self):
        for loader, loader_id in [("forge", 3), ("fabric", 2)]:
            data = curseforge.metadata(self.release(loader), self.versions)
            self.assertEqual(data["gameVersions"], [1, loader_id, 4, 5])
            self.assertEqual(data["displayName"], f"Exiles+ 0.3.0 ({loader.title()})")
            self.assertEqual(data.get("relations", {}).get("projects", []),
                             [{"slug": "fabric-api", "type": "requiredDependency"}] if loader == "fabric" else [])

    def test_missing_ambiguous_or_invalid_version(self):
        for versions in (self.versions[:-1], self.versions + [dict(name="26.4", id=44)],
                         self.versions[:-1] + [dict(name="26.4.1", id=i) for i in (0, False, -1)],
                         self.versions[:-1] + [dict(name="26.4.1", id=4)]):
            with self.assertRaises(SystemExit):
                curseforge.metadata(self.release("fabric"), versions)

    @patch.dict(os.environ, CURSEFORGE_TOKEN="fixture-credential", EXPECTED_SHA512="verified")
    @patch("curseforge.subprocess.run")
    @patch("curseforge.artifact")
    def test_verify_versions_before_single_upload(self, artifact, run):
        artifact.return_value = Path("build/public-release/file.jar"), self.release("fabric"), "verified"
        run.side_effect = [
            subprocess.CompletedProcess([], 0, json.dumps(self.versions).encode() + b"\n200"),
            subprocess.CompletedProcess([], 0, b'{"id":41}\n201')]
        with patch.object(Path, "read_text", return_value="fixture"):
            curseforge.main()
        get, post = run.call_args_list
        self.assertEqual(get.args[0][-1], "https://minecraft.curseforge.com/api/game/versions")
        self.assertNotIn("--form", get.args[0])
        self.assertEqual(post.args[0][-1], "https://minecraft.curseforge.com/api/projects/1910773/upload-file")
        self.assertIn("--form", post.args[0])
        for call in [get, post]:
            self.assertNotIn("fixture-credential", str(call.args))
            self.assertEqual(call.kwargs["input"], b"X-Api-Token: fixture-credential\n")
            self.assertNotIn("--location", call.args[0])

    @patch("curseforge.subprocess.run")
    def test_http_errors_do_not_echo_private_responses_or_retry(self, run):
        for status in (301, 400, 401, 403, 404, 409, 422, 429, 500):
            run.reset_mock()
            run.return_value = subprocess.CompletedProcess([], 0, f"fixture-credential\n{status}".encode())
            with self.assertRaises(SystemExit) as error:
                curseforge.request("fixture-credential", "/test", jar=Path("test.jar"), data={})
            self.assertIn(f"HTTP {status}", str(error.exception))
            self.assertNotIn("fixture-credential", str(error.exception))
            self.assertIn("before retrying", str(error.exception))
            run.assert_called_once()

    @patch.dict(os.environ, CURSEFORGE_TOKEN="fixture-credential", EXPECTED_SHA512="verified")
    @patch("curseforge.request")
    @patch("curseforge.artifact")
    def test_bad_digest_never_contacts_curseforge(self, artifact, request):
        artifact.return_value = Path("invalid.jar"), self.release("forge"), "modified"
        with patch.object(Path, "read_text", return_value="fixture"), self.assertRaises(SystemExit):
            curseforge.main()
        request.assert_not_called()

    def test_same_label_in_another_group(self):
        versions = self.versions[:3] + [
            dict(name="26.4", id=17, gameVersionTypeID=400),
            dict(name="26.4", id=4, gameVersionTypeID=41),
            dict(name="26.4.1", id=5, gameVersionTypeID=41),
        ]
        for order in (versions, list(reversed(versions))):
            self.assertEqual(curseforge.metadata(self.release("forge"), order)["gameVersions"], [1, 3, 4, 5])
        with self.assertRaises(SystemExit):
            curseforge.metadata(self.release("forge"), versions + [dict(name="26.4.1", id=7, gameVersionTypeID=400)])
        with self.assertRaises(SystemExit):
            curseforge.metadata(self.release("forge"), versions + [dict(name="26.4", id=7, gameVersionTypeID=41)])

    def test_exact_release_labels_only(self):
        versions = self.versions[:3] + [dict(name="Minecraft 26.4 ", id=4), self.versions[4]]
        self.assertEqual(curseforge.metadata(self.release("fabric"), versions)["gameVersions"], [1, 2, 4, 5])
        for name in ("26.40", "26.4 Pre-Release 1", "26.4-snapshot", "26.4.0", "26.4.1", None):
            versions[3]["name"] = name
            with self.assertRaises(SystemExit):
                curseforge.metadata(self.release("fabric"), versions)

    @patch("curseforge.request")
    @patch("curseforge.artifact")
    def test_read_only_catalog_and_explicit_recovery(self, artifact, request):
        artifact.return_value = (Path("file.jar"), self.release("fabric"), "digest")
        request.return_value = self.versions + [dict(name="private-response", id=123)]
        with patch.dict(os.environ, GITHUB_EVENT_NAME="workflow_dispatch", CURSEFORGE_TOKEN="fixture",
                        EXPECTED_SHA512="digest", CURSEFORGE_RECOVERY="check"), \
                patch.object(Path, "read_text", return_value="fixture"), redirect_stdout(io.StringIO()) as log:
            curseforge.main()
            request.assert_called_once_with("fixture", "/game/versions")
            self.assertNotIn("private-response", log.getvalue())
            self.assertNotIn("fixture", log.getvalue())
            self.assertIn("Verified forge tags", log.getvalue())
            for bad in ("", "skip", "forge", "arbitrary"):
                with patch.dict(os.environ, CURSEFORGE_RECOVERY=bad), self.assertRaises(SystemExit):
                    curseforge.main()
            request.assert_called_once()
            request.reset_mock()
            request.side_effect = [self.versions, {"id": 44}]
            with patch.dict(os.environ, CURSEFORGE_RECOVERY="fabric"):
                curseforge.main()
            self.assertEqual(request.call_count, 2)
            self.assertEqual(request.call_args.kwargs["data"]["gameVersions"], [1, 2, 4, 5])

    @patch("curseforge.subprocess.run")
    @patch("curseforge.github")
    @patch("curseforge.artifact")
    def test_recovery_requires_the_published_pair_and_original_notes(self, build, github, run):
        target = "b" * 40
        release = dict(tag_name="v0.3.0", target_commitish=target, draft=False, prerelease=False, assets=[])
        tag = {"object": {"type": "commit", "sha": target}}
        with tempfile.TemporaryDirectory() as tmp:
            builds = {}
            for loader in ("fabric", "forge"):
                jar = Path(tmp) / (loader + ".jar")
                jar.write_bytes(loader.encode())
                builds[loader] = (jar, self.release(loader), None)
                release["assets"].append(dict(name=jar.name, state="uploaded", size=len(loader),
                                              digest="sha256:" + hashlib.sha256(jar.read_bytes()).hexdigest()))
            build.side_effect = lambda source, loader: builds[loader]
            github.side_effect = lambda path: tag if path.startswith("git/ref/") else release
            with patch.object(Path, "read_text", return_value="fixture"):
                curseforge.verify_recovery()
                self.assertEqual(run.call_count, 3)
                self.assertIn("merge-base", run.call_args_list[0].args[0])
                self.assertEqual(run.call_args_list[1].args[0][-1], "releases/0.3.0.md")
                self.assertEqual(run.call_args_list[2].args[0][-1], "releases/forge/0.3.0.md")
                for field, value in (("draft", True), ("target_commitish", "f" * 40), ("prerelease", True)):
                    with patch.dict(release, {field: value}), self.assertRaises(SystemExit):
                        curseforge.verify_recovery()
                with patch.dict(release["assets"][1], digest="sha256:" + "e" * 64), self.assertRaises(SystemExit):
                    curseforge.verify_recovery()
                run.side_effect = [None, subprocess.CalledProcessError(1, "git diff")]
                with self.assertRaises(subprocess.CalledProcessError):
                    curseforge.verify_recovery()


if __name__ == "__main__":
    unittest.main()
