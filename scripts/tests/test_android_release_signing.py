"""실제 Gradle 태스크 그래프로 릴리스 서명·운영 광고 설정 차단 검증. JDK 21 필요."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]


@unittest.skipUnless(
    (ROOT / "android/local.properties").is_file(),
    "Android SDK local configuration is required for native Gradle checks",
)
class AndroidReleaseSigningTest(unittest.TestCase):
    def test_release_requires_signing_and_ads_while_debug_remains_available(self):
        with tempfile.TemporaryDirectory(prefix="meochuri-signing-") as directory:
            android = Path(directory) / "android"
            shutil.copytree(
                ROOT / "android", android,
                ignore=shutil.ignore_patterns(
                    ".gradle", "build", "key.properties", "*.jks", "*.keystore",
                    "google-services.json",
                ),
            )
            build_file = android / "app/build.gradle.kts"
            build_file.write_text(build_file.read_text().replace(
                'source = "../.."', f'source = "{ROOT.as_posix()}"',
            ))

            def gradle(task):
                return subprocess.run(
                    ["./gradlew", task, "--dry-run", "--console=plain"],
                    cwd=android, env=os.environ.copy(), capture_output=True,
                    text=True, timeout=180,
                )

            properties = android / "key.properties"
            for label, content in [
                ("missing", None),
                ("incomplete", "storeFile=missing.jks\nkeyAlias=upload\n"),
                ("missing keystore", "storeFile=missing.jks\nkeyAlias=upload\n"
                 "storePassword=test-only\nkeyPassword=test-only\n"),
            ]:
                with self.subTest(configuration=label):
                    if content is not None:
                        properties.write_text(content)
                    result = gradle(":app:bundleRelease")
                    self.assertNotEqual(result.returncode, 0)
                    self.assertIn("Android release", result.stdout + result.stderr)
                    self.assertFalse(list(Path(directory).rglob("*.aab")))

            properties.unlink()
            result = gradle(":app:assembleDebug")
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

            # dry-run 전용 가짜 키 파일: 실제 키·비밀번호를 복사하지 않는 구성 검증
            (android / "fixture.jks").write_bytes(b"dry-run-only")
            properties.write_text("storeFile=fixture.jks\nkeyAlias=upload\n"
                                  "storePassword=test-only\nkeyPassword=test-only\n")
            environment = Path(directory) / ".env.prod"
            valid = {
                "ADMOB_ANDROID_APP_ID": "ca-app-pub-0000000000000000~0000000003",
                "ADMOB_ANDROID_BANNER_ID": "ca-app-pub-0000000000000000/0000000001",
                "ADMOB_ANDROID_INTERSTITIAL_ID": "ca-app-pub-0000000000000000/0000000002",
            }
            for changes in [
                dict.fromkeys(valid, ""),
                {"ADMOB_ANDROID_APP_ID": "invalid"},
                {"ADMOB_ANDROID_BANNER_ID": ""},
                {"ADMOB_ANDROID_INTERSTITIAL_ID": valid["ADMOB_ANDROID_BANNER_ID"]},
                {"ADMOB_ANDROID_INTERSTITIAL_ID": "ca-app-pub-1111111111111111/0000000002"},
                {k: v.replace("0000000000000000", "3940256099942544") for k, v in valid.items()},
                {},
            ]:
                with self.subTest(advertising=changes):
                    values = valid | changes
                    environment.write_text("".join(f'{k}="{v}"\n' for k, v in values.items()))
                    result = gradle(":app:bundleRelease")
                    if changes:
                        self.assertNotEqual(result.returncode, 0)
                        self.assertIn("ADMOB_ANDROID", result.stdout + result.stderr)
                    else:
                        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
