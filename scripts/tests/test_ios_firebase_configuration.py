"""실제 로컬 값 없이 iOS 네이티브 Firebase 환경 선택·실패 차단 검증."""

import base64
import importlib.util
import json
import os
from pathlib import Path
import plistlib
import subprocess
import sys
import tempfile
import unittest
from xml.parsers.expat import ExpatError


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts/validate_ios_firebase.py"
spec = importlib.util.spec_from_file_location("ios_firebase", SCRIPT)
validator = importlib.util.module_from_spec(spec)
spec.loader.exec_module(validator)


class IosFirebaseConfigurationTest(unittest.TestCase):
    def test_all_native_info_plists_disable_automatic_diagnostics_collection(self):
        for name in ["Info.plist", "Info-Debug.plist"]:
            with self.subTest(plist=name):
                info = plistlib.loads((ROOT / "ios/Runner" / name).read_bytes())
                self.assertIs(info.get("FirebaseCrashlyticsCollectionEnabled"), False)

    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        configurations = {}
        for environment, names in [("dev", ["Debug", "Profile-crashlyticsTest"]),
                                   ("prod", ["Profile", "Release"])]:
            path = self.root / f"ios/Runner/{environment}/GoogleService-Info.plist"
            path.parent.mkdir(parents=True)
            path.write_bytes(plistlib.dumps({
                "API_KEY": "fixture-key", "BUNDLE_ID": f"example.{environment}",
                "PROJECT_ID": environment, "GOOGLE_APP_ID": environment + "-app",
            }))
            for name in names:
                configurations[name] = {"projectId": environment, "appId": environment + "-app",
                                        "fileOutput": str(path.relative_to(self.root))}
        (self.root / "firebase.json").write_text(json.dumps({"flutter": {"platforms": {
            "ios": {"buildConfigurations": configurations}}}}))
        self.flag = base64.b64encode(b"ENABLE_CRASHLYTICS_TEST=true").decode()

    def test_all_build_configurations_select_matching_native_plist(self):
        for name, flag, environment in [("Debug", "", "dev"),
                                        ("Profile-crashlyticsTest", self.flag, "dev"),
                                        ("Profile", "", "prod"), ("Release", "", "prod")]:
            with self.subTest(configuration=name):
                selected = validator.validate_configuration(self.root, name, flag, f"example.{environment}")
                self.assertEqual(selected.parent.name, environment)

    def test_missing_malformed_mixed_and_incomplete_configuration_is_rejected(self):
        cases = [("Release", self.flag, "example.prod"),
                 ("Profile-crashlyticsTest", "", "example.dev"),
                 ("Release", "", "example.dev"), ("Unknown", "", "example.prod"),
                 ("Release", "invalid-base64", "example.prod")]
        for configuration, defines, bundle in cases:
            with self.subTest(configuration=configuration, defines=defines):
                with self.assertRaises((ValueError, KeyError)):
                    validator.validate_configuration(self.root, configuration, defines, bundle)
        source = self.root / "ios/Runner/prod/GoogleService-Info.plist"
        valid = plistlib.loads(source.read_bytes())
        for content in [b"malformed", b'<?xml version="1.0"?><plist><dict>',
                        plistlib.dumps({"API_KEY": "fixture-key"}),
                        plistlib.dumps({**valid, "API_KEY": True}),
                        plistlib.dumps({**valid, "API_KEY": ""})]:
            source.write_bytes(content)
            with self.assertRaises((ValueError, plistlib.InvalidFileException, ExpatError)):
                validator.validate_configuration(self.root, "Release", "", "example.prod")
        source.unlink()
        with self.assertRaises(FileNotFoundError):
            validator.validate_configuration(self.root, "Release", "", "example.prod")

    def test_command_failure_omits_configuration_contents(self):
        source = self.root / "ios/Runner/prod/GoogleService-Info.plist"
        source.write_bytes(plistlib.dumps({"API_KEY": "private-fixture-marker"}))
        result = subprocess.run([sys.executable, str(SCRIPT)], env={**os.environ,
            "SRCROOT": str(self.root / "ios"), "CONFIGURATION": "Release", "DART_DEFINES": "",
            "PRODUCT_BUNDLE_IDENTIFIER": "example.prod"}, capture_output=True, text=True)
        self.assertEqual(result.returncode, 1)
        self.assertNotIn("private-fixture-marker", result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
