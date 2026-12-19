"""Android Firebase 클라이언트 키의 Dart 재포함 방지 검사."""

from pathlib import Path
import re
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[2]


class ClientConfigurationTest(unittest.TestCase):
    def test_generated_android_options_do_not_embed_google_api_keys(self):
        pattern = re.compile(r"static const FirebaseOptions android\b.*?\n  \);", re.S)
        for environment in ["dev", "prod"]:
            path = ROOT / f"lib/firebase_options_{environment}.dart"
            with self.subTest(environment=environment):
                block = pattern.search(path.read_text())
                if block:
                    self.assertFalse(
                        bool(re.search(r"AIza[0-9A-Za-z_-]{35}", block.group())),
                        "Android Firebase keys must stay in ignored native configuration",
                    )

    def test_android_native_firebase_configuration_is_not_tracked(self):
        result = subprocess.run(
            ["git", "ls-files", "--", "android/**/google-services.json"],
            cwd=ROOT, capture_output=True, text=True, check=True,
        )
        self.assertEqual(result.stdout, "", "Native Firebase configuration must remain local")


if __name__ == "__main__":
    unittest.main()
