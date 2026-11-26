"""실제 k6 런타임 검증. RUN_K6_TESTS=1일 때 로컬 계약 서버에만 실행."""
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import socket
from pathlib import Path
import subprocess
import tempfile
import threading
import unittest
import uuid

from scripts.tests.test_prepare_search_load_test import fixture

K6 = "grafana/k6@sha256:3d8e5c7f1d53ec59408c2ffbd9943602a0985ffcbd4a2430ec00f3ffca89796e"
SOURCE = Path(__file__).resolve().parents[1] / "load-test"


@unittest.skipUnless(os.environ.get("RUN_K6_TESTS") == "1", "RUN_K6_TESTS=1 필요")
class SearchLoadTestRunner(unittest.TestCase):
    def run_case(self, mode, failure=None, seconds=2):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            bundle = root / "bundle"
            fixture.prepare(bundle, 2, "v1", datetime(2100, 1, 1, tzinfo=timezone.utc))
            data = json.loads((bundle / "testdata.json").read_text())
            tokens = {m["token"]: m["memberId"] for m in data["members"]}
            withdrawn = data["withdrawnMember"]["token"]
            seen, calls = {}, []

            class Handler(BaseHTTPRequestHandler):
                def log_message(self, *args):
                    pass

                def reply(self, status, body, marker=True):
                    payload = body if isinstance(body, bytes) else json.dumps(body).encode()
                    self.send_response(status)
                    self.send_header("Content-Type", "application/json")
                    self.send_header("Content-Length", str(len(payload)))
                    if marker:
                        self.send_header("X-Load-Test-Id", data["runId"])
                    self.end_headers()
                    self.wfile.write(payload)

                def do_GET(self):
                    self.reply(200, {"status": "UP"}, marker=failure != "marker")

                def do_POST(self):
                    body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                    token = self.headers.get("Authorization", "").removeprefix("Bearer ")
                    denied = {"recorded": False, "duplicate": False, "searchSessionId": None, "searchedAt": None}
                    if token == withdrawn:
                        return self.reply(200, {} if failure == "withdrawn" else denied)
                    if token not in tokens:
                        return self.reply(200 if failure == "authentication" else 401, {"message": "invalid token"})
                    if body["resultCount"] < 0:
                        return self.reply(200 if failure == "validation" else 400, {"message": "invalid result count"})
                    probe = body["query"].endswith("-probe")
                    if failure == "member" and probe:
                        return self.reply(200, denied)
                    if failure == "required-consent" and probe:
                        return self.reply(403, {"message": "중요 약관 재동의가 필요합니다."})
                    if not probe:
                        calls.append((tokens[token], body["query"]))
                        if failure == "not-recorded":
                            return self.reply(200, denied)
                        if failure == "invalid-contract":
                            return self.reply(200, {"recorded": True, "duplicate": False})
                        if failure == "invalid-json":
                            return self.reply(200, b"invalid-json")
                        if failure == "server-error":
                            return self.reply(500, {"message": "server error"})
                        if failure == "client-error":
                            return self.reply(401, {"message": "expired"})
                        if failure == "network-error":
                            self.close_connection = True
                            self.connection.shutdown(socket.SHUT_RDWR)
                            return
                    key = (tokens[token], body["query"])
                    duplicate = key in seen
                    session = seen.setdefault(key, str(uuid.uuid4()))
                    self.reply(200, {"recorded": True, "duplicate": duplicate,
                                    "searchSessionId": session, "searchedAt": "2026-11-26T00:00:00Z"},
                               marker=probe or failure != "load-marker")

            server = ThreadingHTTPServer(("0.0.0.0", 0), Handler)
            worker = threading.Thread(target=server.serve_forever, daemon=True)
            worker.start()
            try:
                result = subprocess.run([
                    "docker", "run", "--rm", "--user", f"{os.getuid()}:{os.getgid()}",
                    "--mount", f"type=bind,src={SOURCE},dst=/scripts,readonly",
                    "--mount", f"type=bind,src={bundle / 'testdata.json'},dst=/data/testdata.json,readonly",
                    "--mount", f"type=bind,src={root},dst=/output",
                    "-e", f"BASE_URL=http://host.docker.internal:{server.server_port}",
                    "-e", f"MODE={mode}", "-e", "RPS=2", "-e", "VUS=4", "-e", f"DURATION_SECONDS={seconds}",
                    K6, "run", "--quiet", "/scripts/search-history.js",
                ], capture_output=True, text=True, timeout=seconds + 40)
            finally:
                server.shutdown()
                server.server_close()
                worker.join()
            summary_path = root / "summary.json"
            summary = json.loads(summary_path.read_text()) if summary_path.exists() else {}
            report = result.stdout + result.stderr + json.dumps(summary)
            for member in data["members"] + [data["withdrawnMember"]]:
                self.assertNotIn(member["token"], report)
                self.assertNotIn(member["memberId"], report)
            return result.returncode, summary, calls, report

    def test_real_k6_executes_all_three_distributions(self):
        for mode in ["unique", "duplicate", "single"]:
            with self.subTest(mode=mode):
                code, summary, calls, report = self.run_case(mode)
                self.assertEqual(code, 0)
                self.assertTrue(summary['preflightPassed'])
                self.assertTrue(summary['loadExecuted'])
                self.assertEqual(summary['status'], 'thresholds_passed')
                self.assertIn('[사전 검증] 정상 회원 2/2', report)
                self.assertIn('[본 부하 시작]', report)
                self.assertIn('[본 부하] 예약 요청', report)
                self.assertIn('[실행 결과]', report)
                # 실행 구간 끝의 스케줄링 오차를 허용하고 집계는 실제 수신 건수로 대조
                self.assertGreaterEqual(len(calls), 4)
                self.assertLessEqual(len(calls), 5)
                self.assertEqual(len({m for m, _ in calls}), 1 if mode == "single" else 2)
                metrics = summary["metrics"]
                self.assertEqual(metrics["load_requests"]["values"]["count"], len(calls))
                self.assertEqual(metrics["load_failure"]["values"]["rate"], 0)
                self.assertEqual(metrics["duplicate_responses"]["values"]["count"], len(calls) - 2 if mode == "duplicate" else 0)
                self.assertEqual(metrics["new_sessions"]["values"]["count"], 2 if mode == "duplicate" else len(calls))

    def test_missing_target_marker_and_invalid_consent_stop_before_load(self):
        for failure in ["marker", "member", "required-consent", "withdrawn", "authentication", "validation"]:
            with self.subTest(failure=failure):
                code, summary, calls, report = self.run_case("unique", failure)
                self.assertNotEqual(code, 0)
                self.assertEqual(calls, [])
                self.assertEqual(summary['status'], 'preflight_failed')
                self.assertFalse(summary['loadExecuted'])
                self.assertIsNone(summary['loadFailureRate'])
                self.assertIn('[실행 실패] 사전 검증 실패 · 본 부하 미실행', report)
                if failure == 'required-consent':
                    self.assertIn('member 1/2, HTTP 403', report)

    def test_http_200_misrecording_and_invalid_contract_fail_the_run(self):
        for failure in ["not-recorded", "invalid-contract", "invalid-json", "server-error", "client-error", "network-error", "load-marker"]:
            with self.subTest(failure=failure):
                code, summary, calls, _ = self.run_case("unique", failure)
                self.assertNotEqual(code, 0)
                self.assertGreaterEqual(len(calls), 4)
                self.assertLessEqual(len(calls), 5)
                self.assertEqual(summary["metrics"]["load_failure"]["values"]["rate"], 1)
                self.assertEqual(summary['status'], 'thresholds_failed')
                if failure == "not-recorded":
                    self.assertEqual(summary["metrics"]["not_recorded"]["values"]["count"], len(calls))
                if failure in ("server-error", "client-error"):
                    metric = "http_server_errors" if failure == "server-error" else "http_client_errors"
                    self.assertEqual(summary["metrics"][metric]["values"]["count"], len(calls))
                if failure == "network-error":
                    self.assertEqual(summary["metrics"]["network_errors"]["values"]["count"], len(calls))

    def test_sustained_failures_abort_before_the_configured_duration(self):
        code, summary, calls, _ = self.run_case("unique", "not-recorded", seconds=45)
        self.assertNotEqual(code, 0)
        self.assertGreaterEqual(len(calls), 50)
        self.assertLess(len(calls), 90)
        self.assertEqual(summary["metrics"]["load_failure"]["values"]["rate"], 1)


if __name__ == "__main__":
    unittest.main()
