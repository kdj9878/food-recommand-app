import base64
from datetime import datetime, timedelta, timezone
import hashlib
import hmac
import importlib.util
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout, redirect_stderr
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[1] / "prepare_search_load_test.py"
spec = importlib.util.spec_from_file_location("load_fixture", SCRIPT)
fixture = importlib.util.module_from_spec(spec)
spec.loader.exec_module(fixture)
NOW = datetime(2026, 11, 26, 0, 0, tzinfo=timezone.utc)


class PrepareSearchLoadTest(unittest.TestCase):
    def test_bundle_matches_auth_contract_and_keeps_keys_out_of_stdout(self):
        with tempfile.TemporaryDirectory() as root:
            output = Path(root) / "bundle"
            result = fixture.prepare(output, 3, "2026-09-01", NOW)
            data = json.loads((output / "testdata.json").read_text())
            self.assertEqual(result["members"], 3)
            self.assertEqual(len(data["members"]), 3)
            secret = (output / "backend-auth.env").read_text().splitlines()[0].split("=", 1)[1]
            records = data["members"] + [data["withdrawnMember"]]
            self.assertEqual(len({r["memberId"] for r in records}), 4)
            for record in records:
                header, payload, signature = record["token"].split(".")
                expected = hmac.new(secret.encode(), f"{header}.{payload}".encode(), hashlib.sha256).digest()
                self.assertTrue(hmac.compare_digest(expected, base64.urlsafe_b64decode(signature + "==")))
                claims = json.loads(base64.urlsafe_b64decode(payload + "=="))
                self.assertEqual(claims["sub"], record["memberId"])
                self.assertEqual(claims["exp"], int((NOW + timedelta(hours=3)).timestamp()))
                self.assertNotIn(record["token"], json.dumps(result))
            self.assertNotIn(secret, json.dumps(result))
            sql = (output / "fixtures.sql").read_text()
            self.assertEqual(sql.count("'CONSENTED'"), 3)
            self.assertEqual(sql.count("'WITHDRAWN'"), 1)
            self.assertIn("SET SESSION time_zone = '+00:00'", sql)
            self.assertIn("2026-11-26 00:00:00.000000", sql)
            self.assertIn('INSERT INTO member_consents', sql)
            self.assertIn('ROW_NUMBER() OVER (PARTITION BY consent_type', sql)
            self.assertIn("d.required=b'1'", sql)
            self.assertIn('AND NOT EXISTS', sql)
            self.assertEqual(output.stat().st_mode & 0o777, 0o700)
            self.assertTrue(all(p.stat().st_mode & 0o777 == 0o600 for p in output.iterdir()))

    def test_existing_directory_and_important_files_are_preserved(self):
        with tempfile.TemporaryDirectory() as root:
            output = Path(root)
            important = output / "backend-auth.env"
            important.write_text("preserve-me")
            with self.assertRaises(FileExistsError):
                fixture.prepare(output, 1, "v1", NOW)
            self.assertEqual(important.read_text(), "preserve-me")
            self.assertEqual(list(output.iterdir()), [important])

    def test_rejects_invalid_inputs_before_creating_files(self):
        with tempfile.TemporaryDirectory() as root:
            output = Path(root) / "new"
            for count, policy, now in [(0, "v1", NOW), (10001, "v1", NOW), (1, "'bad", NOW),
                                       (1, "x" * 51, NOW), (1, "v1", NOW.replace(tzinfo=None)),
                                       (1, "v1", NOW.astimezone(timezone(timedelta(hours=9))))]:
                with self.subTest(count=count, policy=policy, now=now), self.assertRaises(ValueError):
                    fixture.prepare(output, count, policy, now)
                self.assertFalse(output.exists())
            with self.assertRaises(ValueError):
                fixture.required_consents_sql({'members': [], 'withdrawnMember': {'memberId': 'invalid'}}, NOW)
            with self.assertRaises(ValueError):
                fixture.required_consents_sql({'members': [], 'withdrawnMember': {'memberId':
                    '00000000-0000-4000-8000-000000000001'}}, NOW.replace(tzinfo=None))

    def test_cli_success_and_failure_do_not_print_credentials(self):
        with tempfile.TemporaryDirectory() as root:
            output = Path(root) / "new"
            cmd = [sys.executable, str(SCRIPT), "--output", str(output), "--members", "1",
                   "--policy-version", "v1", "--issued-at", "2026-11-26T00:00:00Z"]
            ok = subprocess.run(cmd, capture_output=True, text=True)
            self.assertEqual(ok.returncode, 0)
            self.assertEqual(json.loads(ok.stdout)["members"], 1)
            failed = subprocess.run(cmd, capture_output=True, text=True)
            self.assertEqual(failed.returncode, 2)
            self.assertEqual(failed.stdout, "")

    def test_main_uses_utc_default_and_reports_bad_timestamp(self):
        with tempfile.TemporaryDirectory() as root:
            args = [str(SCRIPT), "--output", str(Path(root) / "new"), "--members", "1", "--policy-version", "v1"]
            with patch.object(sys, "argv", args), patch.object(fixture, "datetime") as clock, redirect_stdout(io.StringIO()) as output:
                clock.now.return_value = NOW
                fixture.main()
                clock.now.assert_called_once_with(timezone.utc)
                self.assertEqual(json.loads(output.getvalue())["members"], 1)
            for suffix in [["--issued-at", "bad"], ["--issued-at", "2026-11-26T00:00:00Z"]]:
                with patch.object(sys, "argv", args + suffix), redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as error:
                    fixture.main()
                self.assertEqual(error.exception.code, 2)


if __name__ == "__main__":
    unittest.main()
