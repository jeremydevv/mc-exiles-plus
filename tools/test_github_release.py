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
        self.sha = "a" * 40
        self.tags, self.releases, self.latest = [], [], None
        self.calls = []
        for mock in [
            patch.dict(os.environ, GITHUB_SHA=self.sha, EXPECTED_SHA512=self.digest,
                       GITHUB_REPOSITORY="owner/repo"),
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
        self.assertEqual(args[3:5], ["v1.2.3", str(self.jar)])
        self.releases[0]["assets"].append(dict(name=self.jar.name, size=6, state="uploaded",
            digest="sha256:" + hashlib.sha256(b"player").hexdigest()))

    def publish(self):
        github_release.publish(self.jar, dict(name="Exiles+ 1.2.3", version_number="1.2.3",
                               version_type="release", changelog="Changes"), self.digest)

    def test_retry(self):
        self.publish()
        self.publish()
        self.assertEqual(self.calls, ["git/refs", "releases", "upload", "releases/1"])
        self.assertFalse(self.latest["draft"])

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
