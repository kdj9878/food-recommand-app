"""실제 운영 Nginx 설정의 외부 관리 endpoint 차단 검증."""

import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class NginxAccessTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if not shutil.which("docker") or not shutil.which("openssl"):
            raise unittest.SkipTest("Docker와 OpenSSL이 필요한 Nginx 통합 테스트")
        available = subprocess.run(
            ["docker", "info"], capture_output=True, timeout=20,
        )
        if available.returncode:
            raise unittest.SkipTest("Docker daemon 접근 불가")

        temporary_directory = tempfile.TemporaryDirectory()
        cls.addClassCleanup(temporary_directory.cleanup)
        directory = Path(temporary_directory.name).resolve()
        subprocess.run(
            [
                "openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes",
                "-keyout", str(directory / "privkey.pem"),
                "-out", str(directory / "fullchain.pem"),
                "-days", "1", "-subj", "/CN=api.meochuri.xyz",
            ],
            check=True, capture_output=True, timeout=30,
        )
        # 격리된 upstream으로 프록시 전달 여부 검증
        (directory / "nginx.conf").write_text(
            "events {}\nhttp {\n"
            "include /etc/nginx/production.conf;\n"
            'server { listen 8080; return 200 "upstream\\n"; }\n'
            "}\n",
            encoding="utf-8",
        )
        container_arguments = [
            "--rm", "--network", "none",
            "--add-host", "backend:127.0.0.1",
            "--mount", f"type=bind,src={directory},dst=/etc/nginx/certs,readonly",
            "--mount", f"type=bind,src={directory / 'nginx.conf'},dst=/etc/nginx/nginx.conf,readonly",
            "--mount", f"type=bind,src={ROOT / 'deploy/nginx/conf.d/default.conf'},dst=/etc/nginx/production.conf,readonly",
            "nginx:1.28-alpine",
        ]
        subprocess.run(
            ["docker", "run", *container_arguments, "nginx", "-t"],
            check=True, timeout=120,
        )
        cls.container = subprocess.check_output(
            ["docker", "run", "--detach", *container_arguments],
            text=True, timeout=120,
        ).strip()
        cls.addClassCleanup(
            subprocess.run, ["docker", "rm", "--force", cls.container],
            capture_output=True, timeout=30,
        )

    def test_public_management_endpoints_are_not_proxied(self):
        for path in (
            "/actuator", "/actuator/", "/actuator/info",
            "/actuator/prometheus", "/actuator/prometheus?name=jvm",
            "/actuator/prometheus/", "/actuator/health/liveness",
            "/actuator%2fprometheus", "/%61ctuator/prometheus",
            "//actuator//prometheus", "/api/../actuator/prometheus",
            "/actuator;ignored/prometheus", "/actuator/prometheus;ignored",
            "/ACTUATOR/prometheus",
        ):
            with self.subTest(path=path):
                response = self._request(path)
                self.assertIn("HTTP/1.1 404", response)
                self.assertNotIn("upstream", response)

    def test_public_health_and_api_are_proxied(self):
        for path in ("/actuator/health", "/actuator/health?check=1", "/api/foods"):
            with self.subTest(path=path):
                response = self._request(path)
                self.assertIn("HTTP/1.1 200", response)
                self.assertIn("upstream", response)

    def test_internal_metrics_remain_accessible(self):
        response = self._request("/actuator/prometheus", internal=True)
        self.assertIn("HTTP/1.1 200", response)
        self.assertIn("upstream", response)

    def _request(self, path, internal=False):
        origin = "http://backend:8080" if internal else "https://127.0.0.1"
        result = subprocess.run(
            [
                "docker", "exec", self.container, "wget", "-S", "-O", "-",
                "--no-check-certificate", "--header", "Host: api.meochuri.xyz",
                origin + path,
            ],
            capture_output=True, text=True, timeout=20,
        )
        return result.stdout + result.stderr


if __name__ == "__main__":
    unittest.main()
