import os
import stat
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "deploy" / "ecr-image-exists.sh"


class EcrImageExistsTest(unittest.TestCase):
    def run_script(self, aws_output: str, aws_status: int = 0) -> subprocess.CompletedProcess[str]:
        with tempfile.TemporaryDirectory() as directory:
            fake_aws = Path(directory) / "aws"
            fake_aws.write_text(
                "#!/bin/sh\n"
                f"printf '%s\\n' {aws_output!r}\n"
                f"exit {aws_status}\n",
                encoding="utf-8",
            )
            fake_aws.chmod(fake_aws.stat().st_mode | stat.S_IXUSR)
            environment = os.environ.copy()
            environment["PATH"] = f"{directory}:{environment['PATH']}"
            return subprocess.run(
                ["sh", str(SCRIPT), "recommend-food-backend", "commit-sha"],
                check=False,
                capture_output=True,
                text=True,
                env=environment,
            )

    def test_requires_repository_and_image_tag(self):
        result = subprocess.run(
            ["sh", str(SCRIPT)],
            check=False,
            capture_output=True,
            text=True,
        )

        self.assertEqual(result.returncode, 2)
        self.assertIn("usage:", result.stderr)

    def test_reports_existing_image(self):
        result = self.run_script("1")

        self.assertEqual(result.returncode, 0)
        self.assertEqual(result.stdout, "true\n")
        self.assertEqual(result.stderr, "")

    def test_reports_missing_image(self):
        result = self.run_script("0")

        self.assertEqual(result.returncode, 0)
        self.assertEqual(result.stdout, "false\n")
        self.assertEqual(result.stderr, "")

    def test_rejects_unexpected_image_count(self):
        result = self.run_script("2")

        self.assertEqual(result.returncode, 1)
        self.assertIn("unexpected ECR image count", result.stderr)

    def test_propagates_aws_failure(self):
        result = self.run_script("access denied", aws_status=7)

        self.assertEqual(result.returncode, 7)
        self.assertNotIn("true", result.stdout)
        self.assertNotIn("false", result.stdout)


if __name__ == "__main__":
    unittest.main()
