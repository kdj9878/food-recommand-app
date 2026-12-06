"""실제 운영 Nginx 설정의 외부 관리 endpoint 차단 검증."""

import json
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
        (directory / "upstream.conf").write_text(
            'server { listen 8080; access_log off; return 200 "upstream $http_x_forwarded_for\\n"; }\n',
            encoding="utf-8",
        )
        container_arguments = [
            "--rm", "--network", "none",
            "--add-host", "backend:127.0.0.1",
            "--mount", f"type=bind,src={directory},dst=/etc/nginx/certs,readonly",
            "--mount", f"type=bind,src={directory / 'upstream.conf'},dst=/etc/nginx/conf.d/test-upstream.conf,readonly",
            "--mount", f"type=bind,src={ROOT / 'deploy/nginx/conf.d/default.conf'},dst=/etc/nginx/conf.d/default.conf,readonly",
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

    def test_minimal_access_log_omits_query_headers_and_uses_real_peer(self):
        marker = 'never-retain-query-or-header'
        response = subprocess.run(['docker', 'exec', self.container, 'wget', '-q', '-O', '-',
                        '--no-check-certificate', '--header', 'Host: api.meochuri.xyz',
                        '--header', 'X-Forwarded-For: 198.51.100.99',
                        '--header', 'Authorization: Bearer ' + marker,
                        'https://127.0.0.1/api/foods?query=' + marker],
                       capture_output=True, check=True, timeout=20)
        self.assertIn(b'upstream 127.0.0.1', response.stdout)
        self.assertNotIn(b'198.51.100.99', response.stdout)
        logs = subprocess.check_output(['docker', 'logs', self.container], text=True, timeout=20)
        rows = [json.loads(line) for line in logs.splitlines() if line.startswith('{')]
        self.assertTrue(rows)
        row = rows[-1]
        self.assertEqual('127.0.0.1', row['clientIp'])
        self.assertEqual(200, row['status'])
        self.assertEqual(32, len(row['requestId']))
        self.assertNotIn(marker, logs)
        self.assertNotIn('198.51.100.99', logs)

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
