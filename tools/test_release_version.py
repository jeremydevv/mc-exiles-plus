import os
from pathlib import Path
import subprocess
import tempfile
import unittest

from release_version import changes, check, next_version, notes, prepare


class ReleaseVersionTest(unittest.TestCase):
    def test_precedence_and_resets(self):
        for kinds, expected in [(("patch",), "0.2.2"), (("patch", "minor"), "0.3.0"), (("major", "minor"), "1.0.0")]:
            self.assertEqual(next_version("mod_version=0.2.1", [(k, "note") for k in kinds]), expected)

    def test_requested_patch_requires_forward_stable_patch_only(self):
        source = "mod_version=0.4.2"
        entries = [("patch", "note")]
        self.assertEqual(next_version(source, entries, "0.4.15\n"), "0.4.15")
        for invalid in ("", "0.4.2", "0.4.1", "0.5.1", "1.4.3", "0.4.03", "0.4.3-beta", "0.4.3+build",
                        "0.4.3\n0.4.4", " 0.4.3"):
            with self.subTest(invalid=invalid), self.assertRaises(SystemExit):
                next_version(source, entries, invalid)
        for kind in ("minor", "major"):
            with self.assertRaises(SystemExit):
                next_version(source, entries + [(kind, "note")], "0.4.15")
        with self.assertRaises(SystemExit):
            next_version(source, [], "0.4.15")

    def test_matching_player_notes_and_separate_installation(self):
        files = notes("0.3.0", [("patch", "Restore map prices."), ("minor", "Show shard totals.")])
        fabric, forge = files[Path("releases/0.3.0.md")], files[Path("releases/forge/0.3.0.md")]
        for body in (fabric, forge):
            self.assertLess(body.index("Show shard totals."), body.index("Restore map prices."))
            self.assertEqual(body.count("### Installation"), 1)
        self.assertIn("Fabric API", fabric)
        self.assertNotIn("Fabric API", forge)
        self.assertIn("Forge 68.0.2", forge)

    def test_reject_invalid_input(self):
        for invalid in ["01.2.1", "0.2.1-beta.1"]:
            with self.assertRaises(SystemExit):
                next_version("mod_version=" + invalid, [("minor", "note")])
        with self.assertRaises(SystemExit):
            changes(["releases/changes/17.typo.md"], lambda p: "Example change.")

    def test_prepare_check_and_retry(self):
        self.prepare_candidate("minor", "0.3.0")

    def test_prepare_consumes_reviewed_patch_and_checks_base_target(self):
        self.prepare_candidate("patch", "0.2.15", "0.2.15")

    def prepare_candidate(self, kind, number, target=None):
        with tempfile.TemporaryDirectory() as temp:
            cwd = os.getcwd()
            self.addCleanup(os.chdir, cwd)
            os.chdir(temp)
            def git(*args):
                subprocess.run(["git", *args], check=True, capture_output=True)
            git("init")
            git("config", "user.name", "test")
            git("config", "user.email", "test@example.org")
            Path("releases/changes").mkdir(parents=True)
            Path("releases/forge").mkdir()
            Path("gradle.properties").write_text("mod_version=0.2.1\n")
            Path(f"releases/changes/17.{kind}.md").write_text("Find landmarks on the map.")
            requested = Path("releases/next-patch")
            if target:
                requested.write_text(target + "\n")
            git("add", ".")
            git("commit", "-m", "feature")
            prepare()
            self.assertFalse(requested.exists())
            prepare()
            git("add", "-A")
            git("commit", "-m", "version")
            check("HEAD^", "dev")
            self.assertIn("Find landmarks", Path(f"releases/forge/{number}.md").read_text())
            if target:
                requested.write_text(target)
                with self.assertRaises(SystemExit):
                    check("HEAD^", "dev")
                requested.unlink()
                Path("gradle.properties").write_text("mod_version=0.2.2\n")
                with self.assertRaises(SystemExit):
                    check("HEAD^", "dev")
            Path("gradle.properties").write_text("mod_version=0.4.0\n")
            with self.assertRaises(SystemExit):
                check("HEAD^", "dev")
            os.chdir(cwd)
