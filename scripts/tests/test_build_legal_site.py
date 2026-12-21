"""법적 문서 정적 사이트 생성 회귀 테스트."""

import hashlib
import json
import re
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from scripts import build_legal_site


class BuildLegalSiteTest(unittest.TestCase):
    """문서 경로, 원문 해시와 출력 안전성 검증."""

    def test_developer_site_includes_current_page_and_only_displayed_assets(self):
        """승인한 소개 페이지와 광고 제거 이미지를 기존 배포물에 포함."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            build_legal_site.build(output)
            developer = output / "developer"
            source = build_legal_site.DEVELOPER_SOURCE
            self.assertEqual((source / "index.html").read_bytes(),
                             (developer / "index.html").read_bytes())
            names = {p.name for p in (developer / "assets").iterdir()}
            self.assertEqual({"app-icon.png", "kimchi-jjigae.jpg", "app-recommendations-carousel.jpg",
                              "app-food-detail-no-ad.jpg", "app-favorites.jpg", "app-roulette.jpg"}, names)
            for name in names:
                self.assertEqual((source / "assets" / name).read_bytes(),
                                 (developer / "assets" / name).read_bytes())
            page = (developer / "index.html").read_text()
            self.assertIn('href="https://meochuri.xyz/"', page)
            self.assertIn("좋아요와 룰렛은 로그인 후 이용할 수 있어요.", page)
            self.assertEqual(3, page.count("https://apps.apple.com/kr/app/id6825155650"))
            self.assertNotIn("오늘은 어떤 맛이 끌리나요?", page)

    def test_developer_site_publishes_verified_admob_snippet_as_plain_text(self):
        """확인한 계정 스니펫의 줄바꿈과 내용이 변경 없이 배포물에 포함."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "developer"
            build_legal_site.build_developer_site(output)
            source = (build_legal_site.DEVELOPER_SOURCE / "app-ads.txt").read_bytes()
            self.assertEqual(source, (output / "app-ads.txt").read_bytes())
            self.assertRegex(source.decode(), r"\Agoogle\.com, pub-\d{16}, DIRECT, f08c47fec0942fa0\n\Z")

    def test_developer_site_fails_when_admob_snippet_is_missing(self):
        """광고 판매자 파일 누락 시 인증 파일 없는 산출물의 배포 차단."""
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "source"
            source.mkdir()
            (source / "index.html").write_text("<html lang=ko></html>")
            with patch.object(build_legal_site, "DEVELOPER_SOURCE", source):
                with self.assertRaises(FileNotFoundError):
                    build_legal_site.build_developer_site(Path(temp) / "output")

    def test_developer_site_rejects_external_and_escaping_image_paths(self):
        """원본 디렉터리 외부 파일이 공개 배포물에 포함되는 상황 방지."""
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "source"
            source.mkdir()
            for relative in ("https://example.com/image.png", "assets/../../private.png"):
                with self.subTest(relative=relative):
                    (source / "index.html").write_text(f'<img src="{relative}">')
                    with patch.object(build_legal_site, "DEVELOPER_SOURCE", source):
                        with self.assertRaisesRegex(ValueError, "assets/ 내부"):
                            build_legal_site.build_developer_site(Path(temp) / "output")

    def test_developer_site_fails_when_referenced_image_is_missing(self):
        """이미지 누락을 숨기지 않고 배포 전 생성 단계에서 중단."""
        with tempfile.TemporaryDirectory() as temp:
            source = Path(temp) / "source"
            source.mkdir()
            (source / "index.html").write_text('<img src="assets/missing.jpg">')
            with patch.object(build_legal_site, "DEVELOPER_SOURCE", source):
                with self.assertRaises(FileNotFoundError):
                    build_legal_site.build_developer_site(Path(temp) / "output")

    def test_builds_all_versioned_documents_with_source_hashes(self):
        """모든 확정 원문의 버전 페이지와 동일 바이트 해시 생성."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)
            self.assertEqual(17, len(manifest["documents"]))
            for document in manifest["documents"]:
                source = build_legal_site.ROOT / document["source"]
                self.assertEqual(hashlib.sha256(source.read_bytes()).hexdigest(), document["sha256"])
                relative = document["versionUrl"].split("/legal/", 1)[1]
                self.assertTrue((output / relative / "index.html").is_file())

    def test_builds_indexes_and_escapes_source_markup(self):
        """대표 목록 생성과 원문 HTML 문자 이스케이프."""
        body, _ = build_legal_site.render_markdown("# 제목\n\n## 항목\n\n<script>alert(1)</script>")
        self.assertIn("&lt;script&gt;", body)
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            build_legal_site.build(output)
            self.assertTrue((output / "index.html").is_file())
            self.assertTrue((output / "consents/index.html").is_file())
            css = (output / "assets/legal.css").read_text(encoding="utf-8")
            self.assertIn("nav ol{list-style:none", css)
            support = (output / "support/index.html").read_text(encoding="utf-8")
            self.assertIn('<link rel="canonical" href="https://meochuri.xyz/support">', support)
            self.assertIn("kdj9878+meochuri@gmail.com", support)
            self.assertNotIn("시행일", support)
            parsed = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(1, parsed["schemaVersion"])

    def test_current_aliases_preserve_other_effective_documents(self):
        """처리방침 외 대표 문서는 기존 버전을 유지하고 날짜별 원문은 보존."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)

            self.assertEqual(
                (output / "terms/2026-10-27/index.html").read_bytes(),
                (output / "terms/index.html").read_bytes(),
            )
            self.assertIn("시행일 2026년 12월 21일", (output / "privacy/index.html").read_text())
            self.assertEqual(
                (output / "consents/history-usage/2026-09-01/index.html").read_bytes(),
                (output / "consents/history-usage/index.html").read_bytes(),
            )
            self.assertEqual(
                (output / "consents/crash-diagnostics/2026-10-27/index.html").read_bytes(),
                (output / "consents/crash-diagnostics/index.html").read_bytes(),
            )
            versions = {(item["type"], item["version"]) for item in manifest["documents"]}
            self.assertTrue((output / "terms/2026-11-21/index.html").is_file())
            self.assertTrue((output / "privacy/2026-11-21/index.html").is_file())
            self.assertIn(("SERVICE_TERMS", "2026-09-01"), versions)
            self.assertIn(("SERVICE_TERMS", "2026-11-21"), versions)
            self.assertNotIn(("HISTORY_USAGE", "2026-11-21"), versions)
            self.assertIn(("CRASH_DIAGNOSTICS", "2026-11-21"), versions)

    def test_new_crash_consent_matches_registration_and_preserves_old_snapshot(self):
        """새 선택 동의의 UTC 시각·버전 URL·해시와 기존 게시 원문 보존 검증."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)
            document = next(
                d for d in manifest["documents"]
                if d["type"] == "CRASH_DIAGNOSTICS" and d["version"] == "2026-11-21"
            )
            self.assertEqual(document["effectiveAt"], "2026-11-20T15:00:00Z")
            migration = (build_legal_site.ROOT / "backend/src/main/resources/db/migration/"
                         "V8__register_2026_11_21_crash_diagnostics_consent.sql").read_text()
            self.assertIn(document["versionUrl"], migration)
            self.assertIn(document["sha256"], migration)
            self.assertIn("'2026-11-20 15:00:00.000000'", migration)
            old_snapshot = "consents/crash-diagnostics/2026-09-01/index.html"
            self.assertEqual(
                (build_legal_site.OUTPUT / old_snapshot).read_bytes(),
                (output / old_snapshot).read_bytes(),
            )

    def test_rejects_replacing_versioned_document(self):
        """이미 생성된 날짜 버전의 다른 내용 덮어쓰기 거부."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            build_legal_site.build(output)
            versioned = output / "terms/2026-09-01/index.html"
            versioned.write_text("변조", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "게시된 버전 원문 변경 금지"):
                build_legal_site.build(output)

    def test_privacy_audit_transition_preserves_published_future_snapshot(self):
        """오늘 버전으로 전환하면서 최초 예정본·공고·과거 날짜 원문을 보존."""
        config = json.loads(build_legal_site.CONFIG.read_text())
        revision = next(d for d in config["documents"]
                        if d["type"] == "PRIVACY_POLICY" and d.get("version") == "2026-12-15")
        self.assertIs(revision["current"], False)
        self.assertEqual("2026-12-14T15:00:00Z", revision["effectiveAt"])
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)
            page = (output / "privacy/2026-12-15/index.html").read_text()
            for disclosure in ("120일", "400일", "731일", "Amazon Web Services Korea LLC",
                               "Amazon Corporate Services Korea LLC", "시행일 2026년 12월 15일"):
                self.assertIn(disclosure, page)
            self.assertNotIn("확인 필요", page)
            self.assertNotIn("게시 전 확정", page)
            current = (output / "privacy/2026-12-12/index.html").read_text()
            self.assertIn("120일", current)
            self.assertIn("시행일 2026년 12월 12일", current)
            self.assertEqual(current,
                             (build_legal_site.OUTPUT / "privacy/2026-12-12/index.html").read_text())
            self.assertEqual(page, (build_legal_site.OUTPUT / "privacy/2026-12-15/index.html").read_text())
            original = (output / "privacy/2026-10-27/index.html").read_text()
            self.assertNotIn('<aside', original)
            self.assertEqual((build_legal_site.OUTPUT / "privacy/2026-10-27/index.html").read_text(), original)
            document = next(d for d in manifest["documents"]
                            if d["type"] == "PRIVACY_POLICY" and d["version"] == "2026-12-15")
            migration = (build_legal_site.ROOT / "backend/src/main/resources/db/migration/"
                         "V23__register_2026_12_15_privacy_policy.sql").read_text()
            self.assertIn(document["sha256"], migration)
            self.assertIn(document["versionUrl"], migration)
            self.assertIn("'2026-12-14 15:00:00.000000'", migration)
            notice = (output / "notices/privacy/2026-12-15/index.html").read_text()
            self.assertIn("공고일: 2026년 12월 8일", notice)
            self.assertIn('href="https://meochuri.xyz/legal/privacy/2026-12-15"', notice)
            self.assertIn('href="https://meochuri.xyz/legal/privacy/2026-10-27"', notice)
            self.assertIn('/legal/notices/privacy', (output / "index.html").read_text())
            self.assertEqual(notice, (build_legal_site.OUTPUT / "notices/privacy/2026-12-15/index.html").read_text())
            new_document = next(d for d in manifest["documents"]
                                if d["type"] == "PRIVACY_POLICY" and d["version"] == "2026-12-12")
            reschedule = (build_legal_site.ROOT / "backend/src/main/resources/db/migration/"
                          "V28__reschedule_unaccepted_privacy_policy_to_2026_12_12.sql").read_text()
            self.assertEqual("2026-12-12T08:05:00Z", new_document["effectiveAt"])
            self.assertIn(new_document["sha256"], reschedule)
            self.assertIn(new_document["versionUrl"], reschedule)
            self.assertIn("'2026-12-12 08:05:00.000000'", reschedule)
            new_notice = (output / "notices/privacy/2026-12-12/index.html").read_text()
            self.assertIn("공고일: 2026년 12월 12일", new_notice)
            self.assertIn("이전 예정본으로 다시 전환하지 않는다", new_notice)
            self.assertEqual(new_notice, (output / "notices/privacy/index.html").read_text())
            current_policies = [d for d in config["documents"]
                                if d["type"] == "PRIVACY_POLICY" and d.get("current", True)]
            self.assertEqual(["2026-12-21"], [d["version"] for d in current_policies])

    def test_token_correction_matches_registration_and_preserves_published_policy(self):
        """정정본 대표 전환과 기존 날짜 원문 보존·문서 API 등록값 일치 검증."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)
            document = next(d for d in manifest["documents"]
                            if d["type"] == "PRIVACY_POLICY" and d["version"] == "2026-12-21")
            migration = (build_legal_site.ROOT / "backend/src/main/resources/db/migration/"
                         "V40__register_2026_12_21_privacy_policy.sql").read_text()
            self.assertIn(document["sha256"], migration)
            self.assertIn(document["versionUrl"], migration)
            self.assertEqual("2026-12-21T00:20:42Z", document["effectiveAt"])
            self.assertIn("'2026-12-21 00:20:42.000000'", migration)
            current = (output / "privacy/index.html").read_bytes()
            self.assertEqual(current, (output / "privacy/2026-12-21/index.html").read_bytes())
            self.assertIn("서버 메모리에서 일시 처리", current.decode())
            self.assertNotIn("Backend로 전송하거나", current.decode())
            self.assertEqual((output / "privacy/2026-12-12/index.html").read_bytes(),
                             (build_legal_site.OUTPUT / "privacy/2026-12-12/index.html").read_bytes())

    def test_current_notice_escapes_configured_link_and_title(self):
        """공고 설정의 HTML 문자가 대표 페이지에 실행 가능한 태그로 삽입되지 않음."""
        config = json.loads(build_legal_site.CONFIG.read_text())
        document = next(d for d in config["documents"]
                        if d["type"] == "PRIVACY_POLICY" and d.get("current", True))
        document["noticePath"] = 'notices/"<unsafe>'
        document["noticeTitle"] = '<script>alert("notice")</script>'
        with tempfile.TemporaryDirectory() as temp:
            config_path = Path(temp) / "documents.json"
            config_path.write_text(json.dumps(config))
            output = Path(temp) / "legal"
            with patch.object(build_legal_site, "CONFIG", config_path):
                build_legal_site.build(output)
            current = (output / "privacy/index.html").read_text()
            self.assertNotIn('<script>', current)
            self.assertIn('notices/&quot;&lt;unsafe&gt;', current)
            self.assertIn('&lt;script&gt;', current)

    def test_october_revision_dates_and_preserved_published_snapshots(self):
        """오늘 시행 3종의 UTC·본문 날짜 및 9월·11월 원문 보존 검증."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)
            revised = [d for d in manifest["documents"] if d["version"] == "2026-10-27"]
            migration = (build_legal_site.ROOT / "backend/src/main/resources/db/migration/"
                         "V9__reschedule_unaccepted_legal_documents_to_2026_10_27.sql").read_text()
            self.assertEqual(3, len(revised))
            for document in revised:
                self.assertEqual("2026-10-26T15:00:00Z", document["effectiveAt"])
                source = (build_legal_site.ROOT / document["source"]).read_text()
                self.assertIn("시행일: 2026년 10월 27일", source)
                self.assertIn(document["versionUrl"], source)
                self.assertIn(document["sha256"], migration)
                self.assertIn(document["versionUrl"], migration)
            for document in manifest["documents"]:
                if document["version"] not in {"2026-09-01", "2026-11-21"}:
                    continue
                relative = document["versionUrl"].split("/legal/", 1)[1] + "/index.html"
                self.assertEqual((build_legal_site.OUTPUT / relative).read_bytes(),
                                 (output / relative).read_bytes())


if __name__ == "__main__":
    unittest.main()
