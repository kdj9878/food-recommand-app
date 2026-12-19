"""Firebase 클라이언트 키·네이티브 로컬 설정의 Git 재포함 방지 검사."""

from pathlib import Path
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[2]


class ClientConfigurationTest(unittest.TestCase):
    def test_tracked_client_configuration_does_not_embed_google_api_keys(self):
        result = subprocess.run(
            ["git", "grep", "-I", "-l", "-E", r"AIza[0-9A-Za-z_-]{35}", "--",
             "*.dart", "*.plist", "*.json", "*.yaml"],
            cwd=ROOT, capture_output=True, text=True,
        )
        self.assertEqual(result.returncode, 1,
                         "Google API key literals found in tracked client files: " + result.stdout)

    def test_native_and_generated_firebase_configuration_is_not_tracked(self):
        result = subprocess.run(
            ["git", "ls-files", "--", "android/**/google-services.json",
             "ios/**/GoogleService-Info.plist", "lib/firebase_options_*.dart"],
            cwd=ROOT, capture_output=True, text=True, check=True,
        )
        self.assertEqual(result.stdout, "", "Native Firebase configuration must remain local")


if __name__ == "__main__":
    unittest.main()
