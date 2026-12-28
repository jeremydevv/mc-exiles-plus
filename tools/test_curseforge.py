import json
import os
from pathlib import Path
import subprocess
import unittest
from unittest.mock import patch

import curseforge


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


if __name__ == "__main__":
    unittest.main()
