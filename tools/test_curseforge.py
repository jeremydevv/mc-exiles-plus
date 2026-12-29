from contextlib import redirect_stdout
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import call, patch

import curseforge


@patch.dict(os.environ, GITHUB_EVENT_NAME="push", CURSEFORGE_RECOVERY="", RELEASE_LOADER="fabric")
class CurseForgeTest(unittest.TestCase):
    types = [dict(name="Minecraft 26.4", slug="minecraft-26-4", id=41)]
    versions = [
        dict(name="Client", id=1), dict(name="Fabric", id=2), dict(name="Forge", id=3),
        dict(name="26.4", id=4, gameVersionTypeID=41),
        dict(name="26.4.1", id=5, gameVersionTypeID=41),
    ]

    @staticmethod
    def release(loader):
        return dict(version_number="0.3.0", version_type="release", game_versions=["26.4", "26.4.1"],
                    loaders=[loader], changelog="Use the updated map.")

    def test_loader_metadata(self):
        for loader, loader_id in [("forge", 3), ("fabric", 2)]:
            data = curseforge.metadata(self.release(loader), self.versions, 41)
            self.assertEqual(data["gameVersions"], [1, loader_id, 4, 5])
            self.assertEqual(data["displayName"], f"Exiles+ 0.3.0 ({loader.title()})")
            self.assertEqual(data.get("relations", {}).get("projects", []),
                             [{"slug": "fabric-api", "type": "requiredDependency"}] if loader == "fabric" else [])

    def test_forge_java_tag_comes_from_catalog(self):
        catalog = self.versions + [dict(name="Java 25", id=81), dict(name="Java 21", id=82)]
        data = curseforge.metadata(self.release("forge"), catalog, 41)
        self.assertEqual(data["gameVersions"], [1, 3, 4, 5, 81])
        self.assertNotIn("relations", data)
        types = self.types + [dict(id=52, name="Java")]
        numbers = [dict(name="25", id=90, gameVersionTypeID=1), dict(name="25", id=81, gameVersionTypeID=52)]
        self.assertEqual(curseforge.metadata(self.release("forge"), self.versions + numbers, 41, types), data)
        with self.assertRaises(SystemExit):
            curseforge.metadata(self.release("forge"), catalog + [dict(name="Java 25", id=83)], 41)

    def test_missing_ambiguous_or_invalid_version(self):
        for versions in (self.versions[:-1], self.versions + [dict(name="26.4", id=44, gameVersionTypeID=41)],
                         self.versions[:-1] + [dict(name="26.4.1", id=i, gameVersionTypeID=41) for i in (0, False, -1)],
                         self.versions[:-1] + [dict(name="26.4.1", id=4, gameVersionTypeID=41)]):
            with self.assertRaises(SystemExit):
                curseforge.metadata(self.release("fabric"), versions, 41)

    @patch.dict(os.environ, CURSEFORGE_TOKEN="fixture-credential", EXPECTED_SHA512="verified")
    @patch("curseforge.subprocess.run")
    @patch("curseforge.artifact")
    def test_verify_versions_before_single_upload(self, artifact, run):
        artifact.return_value = Path("build/public-release/file.jar"), self.release("fabric"), "verified"
        run.side_effect = [
            subprocess.CompletedProcess([], 0, json.dumps(self.types).encode() + b"\n200"),
            subprocess.CompletedProcess([], 0, json.dumps(self.versions).encode() + b"\n200"),
            subprocess.CompletedProcess([], 0, b'{"id":41}\n201')]
        with patch.object(Path, "read_text", return_value="fixture"):
            curseforge.main()
        types, get, post = run.call_args_list
        self.assertEqual(types.args[0][-1], "https://minecraft.curseforge.com/api/game/version-types")
        self.assertNotIn("--form", types.args[0])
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
        versions = self.versions + [
            dict(name="26.4", id=17, gameVersionTypeID=400),
            dict(name="26.4.1", id=7, gameVersionTypeID=400),
        ]
        for order in (versions, list(reversed(versions))):
            self.assertEqual(curseforge.metadata(self.release("forge"), order, 41)["gameVersions"], [1, 3, 4, 5])
        conflict = dict(name="26.4", id=9, gameVersionTypeID=41)
        with self.assertRaises(SystemExit):
            curseforge.metadata(self.release("forge"), versions + [conflict], 41)

    def test_duplicate_release_pairs_in_live_catalog(self):
        # The 0.3.0 read-only check returned three 26.4 and two 26.4.1 records.
        types = [dict(name="Minecraft 26.4", slug="minecraft-26-4", id=90730),
                 dict(name="Addons", slug="addons", id=615)]
        versions = self.versions[:3] + [
            dict(name="26.4", id=17534, gameVersionTypeID=615),
            dict(name="26.4", id=17552, gameVersionTypeID=90730),
            dict(name="26.4", id=17557, gameVersionTypeID=1),
            dict(name="26.4.1", id=17636, gameVersionTypeId=90730),
            dict(name="26.4.1", id=17662, gameVersionTypeID=1),
        ]
        for loader, loader_id in (("fabric", 2), ("forge", 3)):
            for rows in (versions, list(reversed(versions))):
                result = curseforge.metadata(self.release(loader), rows, curseforge.minecraft_group(types))
                self.assertEqual(result["gameVersions"], [1, loader_id, 17552, 17636])

    def test_missing_minecraft_version_never_uses_another_group(self):
        for group in (1, 615, None, "41", False):
            wrong = dict(name="26.4.1", id=7, gameVersionTypeID=group)
            with self.assertRaises(SystemExit):
                curseforge.metadata(self.release("fabric"), self.versions[:-1] + [wrong], 41)

    @patch.dict(os.environ, CURSEFORGE_TOKEN="fixture", EXPECTED_SHA512="verified")
    @patch("curseforge.request")
    @patch("curseforge.artifact")
    def test_ambiguous_or_invalid_group_stops_before_submission(self, artifact, request):
        artifact.return_value = Path("file.jar"), self.release("fabric"), "verified"
        row = self.types[0]
        for types in (None, [], [row, dict(row, id=88)], [dict(row, id=True)], [dict(row, id=-1)],
                      [dict(row, name="Minecraft 26.40")], [dict(row, slug="minecraft-26-4-snapshot")]):
            request.reset_mock()
            request.return_value = types
            with patch.object(Path, "read_text", return_value="fixture"), self.assertRaises(SystemExit):
                curseforge.main()
            request.assert_called_once_with("fixture", "/game/version-types")

    def test_exact_release_labels_only(self):
        versions = self.versions[:3] + [dict(name="Minecraft 26.4 ", id=4, gameVersionTypeID=41), self.versions[4]]
        self.assertEqual(curseforge.metadata(self.release("fabric"), versions, 41)["gameVersions"], [1, 2, 4, 5])
        for name in ("26.40", "26.4 Pre-Release 1", "26.4-snapshot", "26.4.0", "26.4.1", None):
            versions[3]["name"] = name
            with self.assertRaises(SystemExit):
                curseforge.metadata(self.release("fabric"), versions, 41)

    @patch("curseforge.request")
    @patch("curseforge.artifact")
    def test_read_only_catalog_and_explicit_recovery(self, artifact, request):
        artifact.return_value = (Path("file.jar"), self.release("fabric"), "digest")
        request.side_effect = [self.types, self.versions + [dict(name="private-response", id=123)]]
        with patch.dict(os.environ, GITHUB_EVENT_NAME="workflow_dispatch", CURSEFORGE_TOKEN="fixture",
                        EXPECTED_SHA512="digest", CURSEFORGE_RECOVERY="check"), \
                patch.object(Path, "read_text", return_value="fixture"), redirect_stdout(io.StringIO()) as log:
            curseforge.main()
            self.assertEqual(request.call_args_list, [
                call("fixture", "/game/version-types"), call("fixture", "/game/versions")])
            self.assertNotIn("private-response", log.getvalue())
            self.assertNotIn("fixture", log.getvalue())
            self.assertIn("Verified forge tags", log.getvalue())
            for bad in ("", "skip", "forge", "arbitrary"):
                with patch.dict(os.environ, CURSEFORGE_RECOVERY=bad), self.assertRaises(SystemExit):
                    curseforge.main()
            self.assertEqual(request.call_count, 2)
            request.reset_mock()
            request.side_effect = [self.types, self.versions, {"id": 44}]
            with patch.dict(os.environ, CURSEFORGE_RECOVERY="fabric"):
                curseforge.main()
            self.assertEqual(request.call_count, 3)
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
