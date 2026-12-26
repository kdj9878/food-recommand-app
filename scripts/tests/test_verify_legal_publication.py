"""HTTPS 전문 게시 일치와 서버 등록 전 배포 순서 검증."""

import io
import json
import unittest
import tempfile
import sys
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError

from scripts import verify_legal_publication as publication


class LegalPublicationTest(unittest.TestCase):
    def response(self, request, **kwargs):
        response = io.BytesIO((publication.OUTPUT / request.full_url.split("/legal/", 1)[1]).read_bytes()
                              if not request.full_url.endswith("/") else
                              (publication.OUTPUT / request.full_url.split("/legal/", 1)[1] / "index.html").read_bytes())
        response.url = request.full_url
        response.status = 200
        return response

    def test_matches_all_published_artifacts_and_rejects_stale_or_missing_pages(self):
        with patch.object(publication, "urlopen", side_effect=self.response) as fetch:
            self.assertEqual(17, publication.verify())
            self.assertEqual(17, fetch.call_count)
        for fault in ("stale", "redirect", "missing", "status"):
            def broken(request, **kwargs):
                if "/ja/terms/" in request.full_url:
                    if fault == "missing":
                        raise HTTPError(request.full_url, 404, "missing", {}, io.BytesIO())
                    result = io.BytesIO(b"stale")
                    result.url = "https://other.test/" if fault == "redirect" else request.full_url
                    result.status = 503 if fault == "status" else 200
                    return result
                return self.response(request, **kwargs)
            with self.subTest(fault=fault), patch.object(publication, "urlopen", side_effect=broken):
                with self.assertRaises((ValueError, HTTPError)) as caught:
                    publication.verify()
                if isinstance(caught.exception, HTTPError):
                    caught.exception.close()

    def test_rejects_untrusted_origin_before_network(self):
        for origin in ("http://meochuri.xyz", "https://user:pass@meochuri.xyz", "https://meochuri.xyz/other"):
            with self.subTest(origin=origin), patch.object(publication, "urlopen") as fetch:
                with self.assertRaises(ValueError):
                    publication.verify(origin)
                fetch.assert_not_called()

    def test_pipeline_publishes_and_checks_documents_before_starting_new_backend(self):
        workflow = (publication.ROOT / ".github/workflows/server-deploy.yml").read_text()
        deploy = workflow.split("\n  deploy:\n", 1)[1]
        sync = deploy.index("- name: Sync legal documents through Systems Manager")
        check = deploy.index("- name: Verify legal publication before database migration")
        start = deploy.index("- name: Deploy server after legal publication")
        self.assertLess(sync, check)
        self.assertLess(check, start)
        self.assertNotIn("python3 /opt/recommend-food/app/run-with-secrets.py /opt/recommend-food/app/deploy.sh", deploy[:start])
        self.assertIn('for part in legal-site.part.*;', deploy[sync:check])
        self.assertNotIn('continue-on-error', deploy[check:start])
        self.assertLess(start, deploy.index('- name: Verify published Japanese documents and API integration'))

    def test_rejects_incomplete_preview_manifest_and_invalid_document_path(self):
        document = {"status": "published", "locale": "ja", "url": "https://other.test/legal/ja/terms",
                    "versionUrl": "https://meochuri.xyz/legal/ja/terms/v1"}
        for documents in ([], [{**document, "status": "preview"}] * 6, [document] * 6):
            with self.subTest(documents=documents), tempfile.TemporaryDirectory() as temp:
                output = Path(temp)
                (output / "manifest.json").write_text(json.dumps({"documents": documents}))
                with patch.object(publication, "urlopen") as fetch, self.assertRaises(ValueError):
                    publication.verify(output=output)
                fetch.assert_not_called()

    def test_api_preserves_policy_identity_and_points_to_exact_published_translations(self):
        manifest = json.loads((publication.OUTPUT / "manifest.json").read_text())
        japanese = [d for d in manifest["documents"] if d.get("locale") == "ja"]
        registry = json.loads((publication.ROOT / "legal-site/japanese-translations.json").read_text())
        titles = {d["source"]: d["title"] for d in registry["documents"]}
        for fault in (None, "wrong-language", "wrong-id", "wrong-url", "missing", "duplicate-type", "redirect", "unavailable"):
            def api(request, **kwargs):
                locale = request.get_header("Accept-language")
                documents = [{"type": d["type"].replace("PRIVACY_POLICY", "PRIVACY_PROCESSING"),
                              "id": d["type"], "version": d["version"], "required": i < 2,
                              "effectiveAt": d["effectiveAt"], "title": titles[d["source"]],
                              "contentUrl": d["versionUrl"] if locale == "ja" else d["versionUrl"].replace("/ja/", "/")}
                             for i, d in enumerate(japanese)]
                if locale == "ja":
                    if fault == "wrong-id": documents[0]["id"] = "different-policy"
                    if fault == "wrong-url": documents[0]["contentUrl"] = "https://example.test/wrong"
                    if fault == "missing": documents.pop()
                    if fault == "duplicate-type": documents[0] = documents[1]
                response = io.BytesIO(json.dumps(documents).encode())
                response.url = "https://other.test/api" if fault == "redirect" else request.full_url
                response.status = 503 if fault == "unavailable" else 200
                response.headers = {"Content-Language": "en" if fault == "wrong-language" else locale}
                return response
            with self.subTest(fault=fault), patch.object(publication, "urlopen", side_effect=api):
                if fault is None:
                    self.assertEqual(6, publication.verify_api())
                else:
                    with self.assertRaises(ValueError): publication.verify_api()

    def test_cli_checks_api_only_after_successful_publication(self):
        for check_api in (False, True):
            args = ["verify_legal_publication.py"] + (["--check-api"] if check_api else [])
            with self.subTest(check_api=check_api), patch.object(sys, "argv", args), \
                    patch.object(publication, "verify", return_value=17), \
                    patch.object(publication, "verify_api", return_value=6) as api, \
                    patch("sys.stdout", io.StringIO()):
                self.assertEqual(0, publication.main())
                self.assertEqual(int(check_api), api.call_count)
        with patch.object(sys, "argv", ["verify_legal_publication.py", "--check-api"]), \
                patch.object(publication, "verify", side_effect=ValueError("not published")), \
                patch.object(publication, "verify_api") as api:
            with self.assertRaises(ValueError): publication.main()
            api.assert_not_called()


if __name__ == "__main__":
    unittest.main()
