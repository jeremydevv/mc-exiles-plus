"""Reproduce a launcher that exits before the client finishes writing its profile."""
import os
from pathlib import Path
import subprocess
import sys
import unittest


# Isolate the process tree so the smoke harness owns exactly one launcher and its children.
EXERCISE = r"""
import pathlib, runpy, subprocess, sys, tempfile, time

harness = runpy.run_path(sys.argv[1])
harness["watch_children"]()
worker = '''
import pathlib, signal, sys, time
profile = pathlib.Path(sys.argv[1])
def shutdown(*_):
    time.sleep(.15)
    (profile / "closed").write_text("done")
    sys.exit(0)
signal.signal(signal.SIGTERM, shutdown)
(profile / "ready").touch()
time.sleep(8)
'''
launcher = '''
import subprocess, sys, time
subprocess.Popen([sys.executable, "-c", sys.argv[1], sys.argv[2]], start_new_session=sys.argv[3] == "detached")
time.sleep(8)
'''
with tempfile.TemporaryDirectory() as folder:
    profile = pathlib.Path(folder)
    process = subprocess.Popen([sys.executable, "-c", launcher, worker, folder, sys.argv[2]], start_new_session=True)
    deadline = time.monotonic() + 4
    while not (profile / "ready").exists() and time.monotonic() < deadline:
        time.sleep(.01)
    harness["stop"](process)
    assert process.poll() is not None
    assert (profile / "closed").is_file(), "The profile must outlive the client"
"""


@unittest.skipUnless(os.name == "posix", "The launch script runs on Unix")
class SmokeCleanupTest(unittest.TestCase):
    def exercise(self, mode):
        script = Path(__file__).with_name("smoke-client")
        subprocess.run([sys.executable, "-c", EXERCISE, str(script), mode], check=True, timeout=16)

    def test_slow_child_exits_before_cleanup(self):
        self.exercise("same-group")

    @unittest.skipUnless(sys.platform == "linux", "Linux can adopt orphaned grandchildren")
    def test_detached_child_exits_before_cleanup(self):
        self.exercise("detached")


if __name__ == "__main__":
    unittest.main()
