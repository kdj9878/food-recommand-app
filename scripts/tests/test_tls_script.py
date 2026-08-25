"""운영 TLS 스크립트의 Certbot 호출 계약 테스트."""

import os
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class TlsScriptTest(unittest.TestCase):
    """SAN 발급과 인증서 이름 유지 계약 검증."""

    def setUp(self):
        """인증서 파일과 Docker 호출 기록용 격리 환경 구성."""
        self.temporary_directory = tempfile.TemporaryDirectory()
        self.deploy_directory = Path(self.temporary_directory.name)
        (self.deploy_directory / ".deploy.env").write_text("IMAGE_TAG=test\n", encoding="utf-8")
        live = self.deploy_directory / "certbot/conf/live/api.meochuri.xyz"
        live.mkdir(parents=True)
        (live / "fullchain.pem").write_text("certificate", encoding="utf-8")
        (live / "privkey.pem").write_text("private-key", encoding="utf-8")
        binary_directory = self.deploy_directory / "bin"
        binary_directory.mkdir()
        self.log = self.deploy_directory / "docker.log"
        docker = binary_directory / "docker"
        docker.write_text('#!/bin/sh\nprintf "%s\\n" "$*" >> "$DOCKER_LOG"\n', encoding="utf-8")
        docker.chmod(0o755)
        install = binary_directory / "install"
        install.write_text("#!/bin/sh\nexit 0\n", encoding="utf-8")
        install.chmod(0o755)
        self.environment = os.environ.copy()
        self.environment.update({
            "DEPLOY_DIR": str(self.deploy_directory),
            "DOCKER_LOG": str(self.log),
            "PATH": f"{binary_directory}:{self.environment['PATH']}",
        })

    def tearDown(self):
        """격리된 TLS 테스트 디렉터리 제거."""
        self.temporary_directory.cleanup()

    def test_issue_requests_api_and_apex_domains(self):
        """확장 발급에 API와 apex 도메인을 모두 전달."""
        self._run("issue", "operator@example.com")
        invocation = self.log.read_text(encoding="utf-8")
        self.assertIn("--cert-name api.meochuri.xyz", invocation)
        self.assertIn("--domain api.meochuri.xyz", invocation)
        self.assertIn("--domain meochuri.xyz", invocation)
        self.assertIn("--expand", invocation)

    def test_renew_keeps_existing_certificate_name(self):
        """자동 갱신에서 기존 인증서 이름 유지."""
        self._run("renew")
        invocation = self.log.read_text(encoding="utf-8")
        self.assertIn("renew --cert-name api.meochuri.xyz", invocation)

    def _run(self, *arguments: str) -> None:
        """격리 환경에서 TLS 스크립트 실행."""
        subprocess.run(
            ["sh", str(ROOT / "deploy/tls.sh"), *arguments],
            check=True,
            env=self.environment,
            capture_output=True,
            text=True,
        )


if __name__ == "__main__":
    unittest.main()
