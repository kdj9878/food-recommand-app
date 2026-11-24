#!/usr/bin/env python3
"""Run a deployment command with Secrets Manager settings on Linux tmpfs.

SecretString must be a JSON object mapping environment names to strings.
No AWS credentials or secret payloads are passed to the command line or logs.
"""

import json
import os
from pathlib import Path
import re
import signal
import subprocess
import sys
import tempfile


TMPFS = Path("/dev/shm")


class SecretError(Exception):
    """A configuration or retrieval failure safe to display to the operator."""


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise SecretError("secret JSON contains duplicate keys")
        result[key] = value
    return result


def fetch_settings(secret_id, region):
    result = subprocess.run(
        ["aws", "secretsmanager", "get-secret-value", "--region", region,
         "--secret-id", secret_id, "--version-stage", "AWSCURRENT",
         "--query", "SecretString", "--output", "json", "--no-cli-pager"],
        capture_output=True, text=True, check=False,
    )
    if result.returncode:
        raise SecretError("Secrets Manager retrieval failed; check EC2 IAM, KMS and network access")
    try:
        payload = json.loads(result.stdout)
        settings = json.loads(payload, object_pairs_hook=unique_object)
    except (ValueError, TypeError):
        raise SecretError("SecretString must contain a JSON object") from None
    if not isinstance(settings, dict) or not settings:
        raise SecretError("SecretString must contain a nonempty JSON object")
    lines = []
    for key, value in settings.items():
        if not re.fullmatch(r"[A-Z][A-Z0-9_]*", key) or not isinstance(value, str):
            raise SecretError("secret entries require environment names and string values")
        # Apple PEM만 기존 애플리케이션이 지원하는 리터럴 개행으로 변환
        if key == "APPLE_PRIVATE_KEY":
            value = value.replace("\r\n", "\n").replace("\n", "\\n")
        if any(character in value for character in ("\n", "\r", "\0")):
            raise SecretError("secret values contain unsupported control characters")
        lines.append(f"{key}={value}\n")
    return "".join(lines)


def require_tmpfs():
    mounts = Path("/proc/mounts").read_text().splitlines()
    if not any(line.split()[1:3] == [str(TMPFS), "tmpfs"] for line in mounts):
        raise SecretError("/dev/shm must be mounted as tmpfs; disk fallback is disabled")


def run(command):
    if not command:
        raise SecretError("usage: run-with-secrets.py <command> [arguments...]")
    required = ("AWS_REGION", "BACKEND_SECRET_ID", "BATCH_SECRET_ID")
    if any(not os.environ.get(key) for key in required):
        raise SecretError("AWS_REGION, BACKEND_SECRET_ID and BATCH_SECRET_ID are required")
    require_tmpfs()
    # 두 Secret 조회·파싱 완료 전에는 파일 생성과 배포 명령 실행 금지
    backend = fetch_settings(os.environ["BACKEND_SECRET_ID"], os.environ["AWS_REGION"])
    batch = fetch_settings(os.environ["BATCH_SECRET_ID"], os.environ["AWS_REGION"])
    with tempfile.TemporaryDirectory(prefix="recommend-food-secrets-", dir=TMPFS) as directory:
        env = os.environ.copy()
        for name, contents in (("backend", backend), ("batch", batch)):
            path = Path(directory) / f"{name}.env"
            with open(path, "x", encoding="utf-8", opener=lambda p, flags: os.open(p, flags, 0o600)) as stream:
                stream.write(contents)
            env[f"{name.upper()}_ENV_FILE"] = str(path)
        child = subprocess.Popen(command, env=env, start_new_session=True)
        previous_handlers = {}
        try:
            for signum in (signal.SIGTERM, signal.SIGINT):
                previous_handlers[signum] = signal.signal(
                    signum, lambda received, frame: os.killpg(child.pid, received)
                )
            status = child.wait()
            return status if status >= 0 else 128 - status
        finally:
            for signum, handler in previous_handlers.items():
                signal.signal(signum, handler)


def main():
    try:
        return run(sys.argv[1:])
    except (SecretError, OSError) as error:
        # 외부 프로세스 stderr, JSON 원문, 경로·환경값이 포함된 예외 출력 방지
        message = str(error) if isinstance(error, SecretError) else "required command or tmpfs access failed"
        print(f"deployment secrets failed: {message}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
