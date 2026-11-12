"""법적 문서 정적 사이트 생성 회귀 테스트."""

import hashlib
import json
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
            self.assertEqual(12, len(manifest["documents"]))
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

    def test_current_aliases_preserve_effective_documents_before_transition(self):
        """대표 URL은 10월 개정 문서로 전환하고 기존 날짜 버전은 보존."""
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "legal"
            manifest = build_legal_site.build(output)

            self.assertEqual(
                (output / "terms/2026-10-27/index.html").read_bytes(),
                (output / "terms/index.html").read_bytes(),
            )
            self.assertEqual(
                (output / "privacy/2026-10-27/index.html").read_bytes(),
                (output / "privacy/index.html").read_bytes(),
            )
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
                if document["version"] == "2026-10-27":
                    continue
                relative = document["versionUrl"].split("/legal/", 1)[1] + "/index.html"
                self.assertEqual((build_legal_site.OUTPUT / relative).read_bytes(),
                                 (output / relative).read_bytes())


if __name__ == "__main__":
    unittest.main()
