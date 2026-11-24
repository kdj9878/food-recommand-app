import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
VALIDATOR = ROOT / "deploy" / "validate-env.sh"


class ValidateDeployEnvTest(unittest.TestCase):
    def setUp(self):
        self.temporary_directory = tempfile.TemporaryDirectory()
        self.directory = Path(self.temporary_directory.name)
        self.backend_env = self.directory / "backend.env"
        self.batch_env = self.directory / "batch.env"
        self.secret_marker = "secret-value-must-not-be-logged"

    def tearDown(self):
        self.temporary_directory.cleanup()

    def write_valid_files(self):
        shared = {
            "DB_USERNAME": "test-user",
            "DB_PASSWORD": self.secret_marker,
            "REDIS_PASSWORD": self.secret_marker,
            "APPLE_CLIENT_ID": "xyz.meochuri.app",
            "APPLE_TEAM_ID": "TEAM123",
            "APPLE_KEY_ID": "KEY123",
            "APPLE_PRIVATE_KEY": self.secret_marker,
            "APPLE_CREDENTIAL_ENCRYPTION_KEYS": "v1=YWJjZA==,v2=ZWZnaA==",
            "HISTORY_USAGE_CONSENT_POLICY_VERSION": "2026-11-21",
        }
        self.backend_env.write_text(
            "\n".join(
                [f"{key}={value}" for key, value in shared.items()]
                + ["JWT_SECRET=" + self.secret_marker,
                   "GOOGLE_SERVER_CLIENT_ID=test-client",
                   "APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v2",
                   "FOOD_IMAGES_BASE_URL=https://images.example.com"]
            )
            + "\n",
            encoding="utf-8",
        )
        self.batch_env.write_text(
            "\n".join(
                [f"{key}={value}" for key, value in shared.items()]
                + [
                    "YOUTUBE_API_KEY=" + self.secret_marker,
                    "APPLE_CREDENTIAL_REENCRYPTION_ENABLED=false",
                    "APPLE_CREDENTIAL_REENCRYPTION_CRON=0 */5 * * * *",
                    "APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE=100",
                    "FOOD_IMAGE_STORAGE_TYPE=s3",
                    "FOOD_IMAGES_S3_BUCKET=recommend-food-food-images-dev-test-000000000000",
                    "AWS_REGION=ap-northeast-2",
                ]
            )
            + "\n",
            encoding="utf-8",
        )

    def run_validator(self):
        return subprocess.run(
            [str(VALIDATOR), str(self.backend_env), str(self.batch_env)],
            capture_output=True,
            check=False,
            text=True,
        )

    def replace_batch_value(self, key, value):
        self.replace_value(self.batch_env, key, value)

    def replace_value(self, path, key, value):
        contents = path.read_text(encoding="utf-8")
        lines = contents.splitlines()
        path.write_text(
            "\n".join(
                f"{key}={value}" if line.startswith(f"{key}=") else line
                for line in lines
            )
            + "\n",
            encoding="utf-8",
        )

    def test_requires_two_env_file_arguments(self):
        result = subprocess.run(
            [str(VALIDATOR)],
            capture_output=True,
            check=False,
            text=True,
        )

        self.assertEqual(2, result.returncode)
        self.assertIn("usage:", result.stderr)

    def test_rejects_missing_database_and_api_secrets_without_logging_values(self):
        for target, key in [("backend", "DB_USERNAME"), ("backend", "DB_PASSWORD"),
                            ("batch", "DB_PASSWORD"), ("batch", "REDIS_PASSWORD"),
                            ("backend", "JWT_SECRET"), ("backend", "GOOGLE_SERVER_CLIENT_ID"),
                            ("batch", "YOUTUBE_API_KEY")]:
            with self.subTest(target=target, key=key):
                self.write_valid_files()
                path = self.backend_env if target == "backend" else self.batch_env
                self.replace_value(path, key, "")
                result = self.run_validator()
                self.assertNotEqual(0, result.returncode)
                self.assertIn(key, result.stderr)
                self.assertNotIn(self.secret_marker, result.stdout + result.stderr)

    def test_accepts_https_image_origins_and_normalized_trailing_slashes(self):
        for value in ["https://example123.cloudfront.net", "https://images.example.com/",
                      "https://images.example.com///", "https://images.example.com:443"]:
            with self.subTest(value=value):
                self.write_valid_files()
                self.replace_value(self.backend_env, "FOOD_IMAGES_BASE_URL", value)
                result = self.run_validator()
                self.assertEqual(0, result.returncode, result.stderr)

    def test_rejects_missing_empty_duplicate_and_invalid_image_configuration(self):
        cases = [("backend", "FOOD_IMAGES_BASE_URL", value) for value in [
            "", " ", "http://images.example.com", "https://images.example.com/path",
            "https://images.example.com?secret=secret-value-must-not-be-logged",
            "https://user:secret-value-must-not-be-logged@images.example.com", "https://images.example.com#hash",
            "https://", "https://images..example.com", "https://-bad.example.com", "https://bad-.example.com",
            "https://images.example.com:", "https://images.example.com:0", "https://images.example.com:65536",
            "https://images.example.com:abc", "https://images.example.com:443:443", "https://images.example.com\\path",
            "https://" + "a" * 64 + ".example.com", "https://" + ".".join(["a" * 63] * 4)]]
        for target, key, value in cases:
            with self.subTest(target=target, key=key, value=value):
                self.write_valid_files()
                path = self.backend_env if target == "backend" else self.batch_env
                self.replace_value(path, key, value)
                result = self.run_validator()
                self.assertNotEqual(0, result.returncode)
                self.assertIn(key, result.stderr)
                self.assertNotIn(self.secret_marker, result.stdout + result.stderr)
        for target, key in [("backend", "FOOD_IMAGES_BASE_URL")]:
            with self.subTest(target=target, key=key):
                self.write_valid_files()
                path = self.backend_env if target == "backend" else self.batch_env
                original = path.read_text()
                path.write_text("\n".join(line for line in original.splitlines() if not line.startswith(key + "=")) + "\n")
                self.assertNotEqual(0, self.run_validator().returncode)
                path.write_text(original + key + "=duplicate\n")
                self.assertIn("duplicate " + key, self.run_validator().stderr)

    def test_rejects_empty_env_file(self):
        self.write_valid_files()
        self.batch_env.write_text("", encoding="utf-8")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("batch env file is missing or empty", result.stderr)

    def test_batch_no_longer_requires_image_storage(self):
        self.write_valid_files()
        contents = self.batch_env.read_text()
        self.batch_env.write_text("\n".join(line for line in contents.splitlines()
                                           if not line.startswith(("FOOD_IMAGE", "AWS_REGION="))) + "\n")
        result = self.run_validator()
        self.assertEqual(0, result.returncode, result.stderr)

    def test_accepts_consistent_apple_configuration(self):
        self.write_valid_files()

        result = self.run_validator()

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("validation passed", result.stdout)
        self.assertNotIn(self.secret_marker, result.stdout + result.stderr)

    def test_rejects_missing_required_value_without_exposing_secrets(self):
        self.write_valid_files()
        contents = self.batch_env.read_text(encoding="utf-8")
        self.batch_env.write_text(
            contents.replace("APPLE_KEY_ID=KEY123", "APPLE_KEY_ID="),
            encoding="utf-8",
        )

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("batch.env has no configured value for APPLE_KEY_ID", result.stderr)
        self.assertNotIn(self.secret_marker, result.stdout + result.stderr)

    def test_rejects_missing_required_entry(self):
        self.write_valid_files()
        contents = self.batch_env.read_text(encoding="utf-8")
        self.batch_env.write_text(
            contents.replace("APPLE_TEAM_ID=TEAM123\n", ""),
            encoding="utf-8",
        )

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("batch.env is missing APPLE_TEAM_ID", result.stderr)

    def test_rejects_placeholder_value(self):
        self.write_valid_files()
        self.replace_batch_value("APPLE_KEY_ID", "<APPLE_SIGN_IN_KEY_ID>")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("batch.env has no configured value for APPLE_KEY_ID", result.stderr)

    def test_rejects_different_apple_client_ids(self):
        self.write_valid_files()
        self.replace_batch_value("APPLE_CLIENT_ID", "xyz.meochuri.app.dev")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("APPLE_CLIENT_ID differs", result.stderr)

    def test_rejects_mismatched_encryption_key_rings(self):
        self.write_valid_files()
        contents = self.batch_env.read_text(encoding="utf-8")
        self.batch_env.write_text(
            contents.replace(
                "APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=YWJjZA==,v2=ZWZnaA==",
                "APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=ZGlmZmVyZW50",
            ),
            encoding="utf-8",
        )

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("APPLE_CREDENTIAL_ENCRYPTION_KEYS differs", result.stderr)

    def test_rejects_active_key_version_absent_from_key_ring(self):
        self.write_valid_files()
        contents = self.backend_env.read_text(encoding="utf-8")
        self.backend_env.write_text(
            contents.replace(
                "APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v2",
                "APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v3",
            ),
            encoding="utf-8",
        )

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn(
            "apple_credential_encryption_active_key_version is absent",
            result.stderr.lower(),
        )

    def test_rejects_different_history_consent_policy_versions(self):
        self.write_valid_files()
        self.replace_batch_value(
            "HISTORY_USAGE_CONSENT_POLICY_VERSION", "outdated-version"
        )

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("HISTORY_USAGE_CONSENT_POLICY_VERSION differs", result.stderr)

    def test_rejects_duplicate_required_key(self):
        self.write_valid_files()
        with self.backend_env.open("a", encoding="utf-8") as file:
            file.write("APPLE_CLIENT_ID=duplicate.example\n")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("duplicate APPLE_CLIENT_ID entries", result.stderr)

    def test_accepts_enabled_reencryption_with_matching_active_key(self):
        self.write_valid_files()
        self.replace_batch_value("APPLE_CREDENTIAL_REENCRYPTION_ENABLED", "true")
        with self.batch_env.open("a", encoding="utf-8") as file:
            file.write("APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v2\n")

        result = self.run_validator()

        self.assertEqual(0, result.returncode, result.stderr)

    def test_rejects_enabled_reencryption_without_active_key(self):
        self.write_valid_files()
        self.replace_batch_value("APPLE_CREDENTIAL_REENCRYPTION_ENABLED", "true")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn(
            "batch.env is missing APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION",
            result.stderr,
        )

    def test_rejects_invalid_reencryption_enabled_value(self):
        self.write_valid_files()
        self.replace_batch_value("APPLE_CREDENTIAL_REENCRYPTION_ENABLED", "yes")

        result = self.run_validator()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("invalid APPLE_CREDENTIAL_REENCRYPTION_ENABLED", result.stderr)

    def test_rejects_invalid_reencryption_batch_size(self):
        for value in ("0", "not-a-number"):
            with self.subTest(value=value):
                self.write_valid_files()
                self.replace_batch_value(
                    "APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE", value
                )

                result = self.run_validator()

                self.assertNotEqual(0, result.returncode)
                self.assertIn(
                    "invalid APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE",
                    result.stderr,
                )


if __name__ == "__main__":
    unittest.main()
