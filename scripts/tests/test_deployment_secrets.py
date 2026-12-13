import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import runpy
import signal
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("deployment_secrets", ROOT / "deploy/run-with-secrets.py")
secrets = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(secrets)


class DeploymentSecretsTest(unittest.TestCase):
    def test_docker_builds_disable_record_upload_and_keep_image_push(self):
        workflow = (ROOT / ".github/workflows/server-deploy.yml").read_text()
        build_job = workflow.split("\n  build-images:\n", 1)[1].split(
            "\n  publish-food-images:\n", 1
        )[0]
        settings, steps = build_job.split("    steps:\n", 1)
        self.assertIn('    env:\n      DOCKER_BUILD_RECORD_UPLOAD: "false"\n', settings)
        build_steps = [step for step in steps.split("      - ")
                       if "uses: docker/build-push-action@" in step]
        self.assertEqual(len(build_steps), 2)
        for step in build_steps:
            with self.subTest(step=step.splitlines()[0]):
                self.assertNotIn("DOCKER_BUILD_RECORD_UPLOAD:", step)
                self.assertIn("          push: true\n", step)

    def response(self, settings):
        return subprocess.CompletedProcess([], 0, json.dumps(json.dumps(settings)), "")

    def test_fetches_current_version_without_logging_or_interpolating_values(self):
        value = 'password-$VALUE-#-"-\'-= '
        with patch.object(secrets.subprocess, "run", return_value=self.response({
            "DB_PASSWORD": value, "APPLE_PRIVATE_KEY": "first\r\nsecond\n"
        })) as aws:
            result = secrets.fetch_settings("backend-id", "ap-northeast-2")
        self.assertEqual(f"DB_PASSWORD={value}\nAPPLE_PRIVATE_KEY=first\\nsecond\\n\n", result)
        self.assertIn("AWSCURRENT", aws.call_args.args[0])
        self.assertNotIn(value, str(aws.call_args))

    def test_rejects_bad_payloads_without_exposing_values(self):
        marker = "never-log-this-secret"
        payloads = [None, "not-json-" + marker, "[]", "{}",
                    '{"A":"' + marker + '","A":"duplicate"}',
                    json.dumps({"INVALID-KEY": marker}), json.dumps({"A": 123}),
                    json.dumps({"A": marker + "\nB=injected"}),
                    json.dumps({"A": marker + "\r"}), json.dumps({"A": marker + "\0"})]
        for payload in payloads:
            with self.subTest(payload=payload), patch.object(secrets.subprocess, "run", return_value=
                    subprocess.CompletedProcess([], 0, json.dumps(payload), marker)):
                with self.assertRaises(secrets.SecretError) as error:
                    secrets.fetch_settings("id", "region")
                self.assertNotIn(marker, str(error.exception))
        with patch.object(secrets.subprocess, "run", return_value=
                subprocess.CompletedProcess([], 1, marker, marker)):
            with self.assertRaises(secrets.SecretError) as error:
                secrets.fetch_settings("id", "region")
            self.assertNotIn(marker, str(error.exception))

    def test_requires_command_configuration_and_tmpfs(self):
        with self.assertRaises(secrets.SecretError):
            secrets.run([])
        with patch.dict(os.environ, {}, clear=True), self.assertRaises(secrets.SecretError):
            secrets.run(["true"])
        with patch.object(Path, "read_text", return_value="device /dev/shm ext4 rw 0 0\n"):
            with self.assertRaises(secrets.SecretError):
                secrets.require_tmpfs()
        with patch.object(Path, "read_text", return_value="tmpfs /dev/shm tmpfs rw 0 0\n"):
            secrets.require_tmpfs()

    def test_main_sanitizes_os_errors_and_configuration_failures(self):
        for error in (OSError("sensitive-path"), secrets.SecretError("safe-message")):
            stderr = io.StringIO()
            with patch.object(secrets, "run", side_effect=error), contextlib.redirect_stderr(stderr):
                self.assertEqual(1, secrets.main())
            self.assertNotIn("sensitive-path", stderr.getvalue())

    def test_script_entry_reports_missing_command(self):
        with patch.object(sys, "argv", ["run-with-secrets.py"]), \
                contextlib.redirect_stderr(io.StringIO()) as stderr:
            with self.assertRaises(SystemExit) as error:
                runpy.run_path(str(ROOT / "deploy/run-with-secrets.py"), run_name="__main__")
        self.assertEqual(1, error.exception.code)
        self.assertIn("usage:", stderr.getvalue())

    def test_wrapper_runs_deployment_once_with_loaded_settings(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "validate-env.sh").write_text(
                '#!/bin/sh\ncat "$1" "$2" >> "$DEPLOY_DIR/loaded-settings"\nexit 23\n')
            (root / "validate-env.sh").chmod(0o700)
            with patch.dict(os.environ, {"DEPLOY_DIR": str(root), "AWS_REGION": "region",
                                         "BACKEND_SECRET_ID": "backend", "BATCH_SECRET_ID": "batch"}), \
                    patch.object(secrets, "TMPFS", root), patch.object(secrets, "require_tmpfs"), \
                    patch.object(secrets, "fetch_settings", side_effect=["A=backend\n", "A=batch\n"]) as fetch:
                status = secrets.run(["sh", str(ROOT / "deploy/deploy.sh"), "example", "tag"])
            self.assertEqual(23, status)
            self.assertEqual(2, fetch.call_count)
            self.assertEqual("A=backend\nA=batch\n", (root / "loaded-settings").read_text())
            self.assertFalse(list(root.glob("recommend-food-secrets-*")))

    def test_tls_renewal_does_not_need_secrets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / ".deploy.env").write_text("IMAGE_TAG=example\n")
            (root / "docker").write_text(
                '#!/bin/sh\n[ "$BACKEND_ENV_FILE" = /dev/null ] || exit 10\n'
                '[ "$BATCH_ENV_FILE" = /dev/null ] || exit 11\n'
                'printf "%s\\n" "$*" > "$DEPLOY_DIR/command"\n')
            (root / "docker").chmod(0o700)
            env = dict(os.environ, DEPLOY_DIR=str(root),
                       PATH=str(root) + os.pathsep + os.environ["PATH"])
            for key in ("AWS_REGION", "BACKEND_SECRET_ID", "BATCH_SECRET_ID"):
                env.pop(key, None)
            result = subprocess.run(["sh", str(ROOT / "deploy/tls.sh"), "dry-run"],
                                    env=env, text=True, capture_output=True)
            self.assertEqual(0, result.returncode, result.stderr)
            self.assertIn("--dry-run", (root / "command").read_text())

    def test_command_reads_private_files_and_cleanup_preserves_old_env(self):
        for exit_code in (0, 7, -signal.SIGTERM):
            with self.subTest(exit_code=exit_code), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                legacy = root / "backend.env"
                legacy.write_text("original-important-file")
                report = root / "report.json"
                code = """
import json, os, pathlib, signal, stat, sys
paths = [pathlib.Path(os.environ[key]) for key in ('BACKEND_ENV_FILE', 'BATCH_ENV_FILE')]
assert all(stat.S_IMODE(path.stat().st_mode) == 0o600 for path in paths)
assert stat.S_IMODE(paths[0].parent.stat().st_mode) == 0o700
assert paths[0].read_text() == 'DB_PASSWORD=mock-secret-$VALUE=#\\n'
assert paths[1].read_text() == 'YOUTUBE_API_KEY=mock-youtube\\n'
pathlib.Path(sys.argv[1]).write_text(json.dumps([str(path) for path in paths]))
if int(sys.argv[2]) < 0:
    os.kill(os.getpid(), signal.SIGTERM)
sys.exit(int(sys.argv[2]))
"""
                with patch.dict(os.environ, {"AWS_REGION": "region", "BACKEND_SECRET_ID": "backend",
                                             "BATCH_SECRET_ID": "batch"}), \
                        patch.object(secrets, "TMPFS", root), patch.object(secrets, "require_tmpfs"), \
                        patch.object(secrets, "fetch_settings", side_effect=[
                            "DB_PASSWORD=mock-secret-$VALUE=#\n", "YOUTUBE_API_KEY=mock-youtube\n"]):
                    result = secrets.run([sys.executable, "-c", code, str(report), str(exit_code)])
                self.assertEqual(exit_code if exit_code >= 0 else 143, result)
                self.assertEqual("original-important-file", legacy.read_text())
                self.assertTrue(all(not Path(path).exists() for path in json.loads(report.read_text())))
                self.assertFalse(list(root.glob("recommend-food-secrets-*")))

    def test_second_lookup_failure_does_not_run_command_or_create_files(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.dict(os.environ, {"AWS_REGION": "region", "BACKEND_SECRET_ID": "backend",
                                       "BATCH_SECRET_ID": "batch"}), \
                patch.object(secrets, "TMPFS", Path(directory)), patch.object(secrets, "require_tmpfs"), \
                patch.object(secrets, "fetch_settings", side_effect=["A=secret\n", secrets.SecretError("failed")]), \
                patch.object(secrets.subprocess, "Popen") as command:
            with self.assertRaises(secrets.SecretError):
                secrets.run(["deploy"])
            command.assert_not_called()
            self.assertEqual([], list(Path(directory).iterdir()))

    def test_forwards_termination_to_command_group_and_restores_handlers(self):
        original_handler = signal.getsignal(signal.SIGTERM)
        with tempfile.TemporaryDirectory() as directory, \
                patch.dict(os.environ, {"AWS_REGION": "region", "BACKEND_SECRET_ID": "backend",
                                       "BATCH_SECRET_ID": "batch"}), \
                patch.object(secrets, "TMPFS", Path(directory)), patch.object(secrets, "require_tmpfs"), \
                patch.object(secrets, "fetch_settings", return_value="A=secret\n"), \
                patch.object(secrets.subprocess, "Popen") as popen, patch.object(os, "killpg") as kill:
            child = popen.return_value
            child.pid = 12345

            def terminate():
                signal.getsignal(signal.SIGTERM)(signal.SIGTERM, None)
                return -signal.SIGTERM

            child.wait.side_effect = terminate
            self.assertEqual(143, secrets.run(["deploy"]))
            kill.assert_called_once_with(12345, signal.SIGTERM)
            self.assertEqual([], list(Path(directory).iterdir()))
        self.assertEqual(original_handler, signal.getsignal(signal.SIGTERM))

    def test_spawn_failure_cleans_up_files(self):
        with tempfile.TemporaryDirectory() as directory, \
                patch.dict(os.environ, {"AWS_REGION": "region", "BACKEND_SECRET_ID": "backend",
                                       "BATCH_SECRET_ID": "batch"}), \
                patch.object(secrets, "TMPFS", Path(directory)), patch.object(secrets, "require_tmpfs"), \
                patch.object(secrets, "fetch_settings", return_value="A=secret\n"), \
                patch.object(secrets.subprocess, "Popen", side_effect=FileNotFoundError("command")):
            with self.assertRaises(FileNotFoundError):
                secrets.run(["missing-command"])
            self.assertEqual([], list(Path(directory).iterdir()))

    def test_deploy_validates_before_docker_and_retains_image_rollback(self):
        for failure in ("validation", "pull", "health", "diagnostics", "log-timeout", "none"):
            with self.subTest(failure=failure), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                (root / "nginx/certs").mkdir(parents=True)
                for certificate in ("fullchain.pem", "privkey.pem"):
                    (root / "nginx/certs" / certificate).write_text("test-certificate")
                (root / ".deploy.env").write_text("ECR_REGISTRY=example\nIMAGE_TAG=previous\n")
                (root / "validate-env.sh").write_text(
                    '#!/bin/sh\n[ "$1" = "$BACKEND_ENV_FILE" ] || exit 10\n'
                    '[ "$2" = "$BATCH_ENV_FILE" ] || exit 11\n'
                    '[ "$FAILURE" != validation ]\n')
                (root / "validate-env.sh").chmod(0o700)
                (root / "aws").write_text("#!/bin/sh\nprintf test-password\n")
                (root / "aws").chmod(0o700)
                (root / "timeout").write_text(
                    '#!/bin/sh\necho "$*" >> "$DEPLOY_DIR/timeout-calls"\n'
                    'case "$*" in\n'
                    '  *" logs "*) if [ "$FAILURE" = log-timeout ]; then exit 124; fi ;;\n'
                    'esac\n[ "$1" != -k ] || shift 2\nshift\nexec "$@"\n')
                (root / "timeout").chmod(0o700)
                (root / "docker").write_text(
                    '#!/bin/sh\necho "$*" >> "$DEPLOY_DIR/docker-calls"\n'
                    'case "$*" in\n'
                    '  "login "*) cat >/dev/null ;;\n'
                    '  *" pull") [ "$FAILURE" != pull ] ;;\n'
                    '  *" up "*)\n'
                    '    if [ "$FAILURE" != none ] && ! test -f "$DEPLOY_DIR/failed-once"; then\n'
                    '      touch "$DEPLOY_DIR/failed-once"; exit 1\n'
                    '    fi ;;\n'
                    '  *" ps --all --quiet backend")\n'
                    '    [ "$FAILURE" != diagnostics ] || exit 1\n'
                    '    printf failed-backend ;;\n'
                    '  inspect*) printf \'{"status":"restarting","oomKilled":false}\' ;;\n'
                    '  *" logs "*)\n'
                    '    [ "$FAILURE" != diagnostics ] || exit 1\n'
                    '    python3 -c \'print("x" * 20000); print("Caused by: migration source mismatch")\' ;;\n'
                    'esac\n')
                (root / "docker").chmod(0o700)
                (root / "backend.env").write_text("legacy-preserved")
                env = dict(os.environ, DEPLOY_DIR=str(root),
                           AWS_REGION="region", BACKEND_ENV_FILE="temporary-backend",
                           BATCH_ENV_FILE="temporary-batch", FAILURE=failure,
                           PATH=str(root) + os.pathsep + os.environ["PATH"])
                result = subprocess.run(["sh", str(ROOT / "deploy/deploy.sh"), "example", "next"],
                                        env=env, text=True, capture_output=True)
                self.assertEqual(0 if failure == "none" else 1, result.returncode, result.stderr)
                state = (root / ".deploy.env").read_text()
                self.assertIn("IMAGE_TAG=" + ("next" if failure == "none" else "previous"), state)
                self.assertEqual("legacy-preserved", (root / "backend.env").read_text())
                if failure == "validation":
                    self.assertFalse((root / "docker-calls").exists())
                if failure in ("health", "diagnostics", "log-timeout"):
                    calls = (root / "docker-calls").read_text()
                    self.assertEqual(2, calls.count(" up -d"))
                    self.assertIn("restart nginx", calls)
                    self.assertIn("end failed backend diagnostics", result.stdout)
                    self.assertLess(len(result.stdout.encode()), 21000)
                    self.assertNotIn("test-password", result.stdout)
                    self.assertNotIn("legacy-preserved", result.stdout)
                    timeouts = (root / "timeout-calls").read_text()
                    self.assertTrue(all(line.startswith('-k 2 ') for line in timeouts.splitlines()))
                    self.assertIn("5 docker compose", timeouts)
                    self.assertIn("10 docker compose", timeouts)
                    if failure == "health":
                        self.assertIn('"oomKilled":false', result.stdout)
                        self.assertIn("Caused by: migration source mismatch", result.stdout)
                        self.assertLess(calls.index("logs --no-color"), calls.rindex(" up -d"))
                        self.assertNotIn(".Config.Env", calls)
                    elif failure == "log-timeout":
                        self.assertNotIn("migration source mismatch", result.stdout)
                else:
                    self.assertNotIn("failed backend diagnostics", result.stdout)

    def test_kms_policy_and_secrets_are_scoped_and_retained(self):
        template = json.loads((ROOT / "deploy/application-secrets-stack.json").read_text())
        resources = template["Resources"]
        for name in ("BackendSecret", "BatchSecret", "SecretsKey"):
            self.assertEqual("Retain", resources[name]["DeletionPolicy"])
            self.assertEqual("Retain", resources[name]["UpdateReplacePolicy"])
        self.assertTrue(resources["SecretsKey"]["Properties"]["EnableKeyRotation"])
        for name in ("BackendSecret", "BatchSecret"):
            properties = resources[name]["Properties"]
            self.assertEqual({"Fn::GetAtt": ["SecretsKey", "Arn"]}, properties["KmsKeyId"])
            self.assertNotIn("SecretString", properties)
        statements = resources["Ec2ReadPolicy"]["Properties"]["PolicyDocument"]["Statement"]
        self.assertEqual("secretsmanager:GetSecretValue", statements[0]["Action"])
        self.assertEqual("kms:Decrypt", statements[1]["Action"])
        self.assertIn("kms:ViaService", statements[1]["Condition"]["StringEquals"])
        self.assertEqual(statements[0]["Resource"],
                         statements[1]["Condition"]["StringEquals"]["kms:EncryptionContext:SecretARN"])

    def test_management_policy_preserves_privilege_boundaries(self):
        policy = json.loads((ROOT / "deploy/application-secrets-management-policy.json").read_text())
        statements = {statement["Sid"]: statement for statement in policy["Statement"]}
        actions = {action for statement in policy["Statement"] for action in statement["Action"]}
        self.assertFalse(any("*" in action for action in actions))
        self.assertTrue(actions.isdisjoint({"iam:AttachUserPolicy", "iam:PutUserPolicy", "iam:PassRole",
                                           "secretsmanager:GetSecretValue", "secretsmanager:DeleteSecret",
                                           "kms:DisableKey", "kms:ScheduleKeyDeletion", "cloudformation:DeleteStack"}))
        stack = statements["ManageProductionSecretsStack"]["Resource"]
        self.assertTrue(stack.endswith(":stack/recommend-food-prod-application-secrets/*"))
        for name in ("CreateTaggedProductionSecretsKeyThroughCloudFormation",
                     "ManageTaggedProductionSecretsKeyThroughCloudFormation",
                     "ManageDeploymentRoleInlinePolicyThroughCloudFormation"):
            self.assertEqual("cloudformation.amazonaws.com",
                             statements[name]["Condition"]["ForAnyValue:StringEquals"]["aws:CalledVia"])
        self.assertTrue(statements["ManageDeploymentRoleInlinePolicyThroughCloudFormation"]["Resource"]
                        .endswith(":role/recommend-food-ec2-role"))
        tags = {tag["Key"]: tag["Value"] for tag in json.loads(
            (ROOT / "deploy/application-secrets-stack.json").read_text())
            ["Resources"]["SecretsKey"]["Properties"]["Tags"]}
        for key, value in tags.items():
            expected = "prod" if key == "Environment" else value
            self.assertEqual(expected, statements["CreateTaggedProductionSecretsKeyThroughCloudFormation"]
                             ["Condition"]["StringEquals"][f"aws:RequestTag/{key}"])
            self.assertEqual(expected, statements["ManageTaggedProductionSecretsKeyThroughCloudFormation"]
                             ["Condition"]["StringEquals"][f"aws:ResourceTag/{key}"])


if __name__ == "__main__":
    unittest.main()
