"""내부 전용 빌드 인자와 배포 제한 검증. 실제 빌드·업로드 실행 없음."""

import os
from pathlib import Path
import plistlib
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts/build-internal-testflight.sh"


class InternalTestFlightBuildTest(unittest.TestCase):
    def test_export_is_local_and_cannot_be_distributed_externally(self):
        with (ROOT / "ios/ExportOptions-InternalTestFlight.plist").open("rb") as stream:
            options = plistlib.load(stream)
        self.assertEqual(options["method"], "app-store-connect")
        self.assertEqual(options["destination"], "export")
        self.assertIs(options["testFlightInternalTestingOnly"], True)
        self.assertIs(options["manageAppVersionAndBuildNumber"], False)

    def test_build_uses_production_flavor_and_separate_test_option(self):
        with tempfile.TemporaryDirectory() as directory:
            executable = Path(directory) / "flutter"
            executable.write_text('#!/bin/sh\nprintf "%s\\n" "$@"\n')
            executable.chmod(0o755)
            result = subprocess.run(
                ["bash", str(SCRIPT), "42"],
                env={**os.environ, "PATH": directory + os.pathsep + os.environ["PATH"]},
                capture_output=True, text=True, check=True,
            )
        args = result.stdout.splitlines()
        self.assertEqual(args[:3], ["build", "ipa", "--release"])
        self.assertIn("--build-number=42", args)
        self.assertIn("--dart-define=ENABLE_INTERNAL_CRASH_TEST=true", args)
        self.assertIn("--dart-define=ENABLE_CRASHLYTICS_TEST=false", args)
        self.assertIn("--export-options-plist=ios/ExportOptions-InternalTestFlight.plist", args)
        self.assertFalse(any(arg.startswith("--flavor") for arg in args))
        self.assertFalse(any("API_PROXY=" in arg or "API_BASE_URL=" in arg for arg in args))

    def test_missing_invalid_or_extra_arguments_are_rejected(self):
        for args in [[], ["0"], ["-1"], ["abc"], ["6", "--flavor=crashlyticsTest"]]:
            with self.subTest(args=args):
                result = subprocess.run(
                    ["bash", str(SCRIPT), *args], capture_output=True, text=True,
                )
                self.assertEqual(result.returncode, 2)

    def test_help_does_not_build(self):
        result = subprocess.run(
            ["bash", str(SCRIPT), "--help"], capture_output=True, text=True, check=True,
        )
        self.assertIn("Usage:", result.stdout)


if __name__ == "__main__":
    unittest.main()
