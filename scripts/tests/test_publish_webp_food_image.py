import hashlib
import json
from pathlib import Path
import runpy
import sys
import unittest
from unittest.mock import patch

import publish_webp_food_image as webp
import test_food_image_publication as original
from test_upload_food_images import BUCKET, BASE_URL


class PublishWebpFoodImageTest(unittest.TestCase):
    def setUp(self):
        self.fixture = original.FoodImagePublicationTest()
        self.fixture.setUp()
        self.root = self.fixture.root
        self.key = "assets/images/foods/webp-v1/japchae.webp"
        self.manifest = self.variant("current", b"current-webp", self.fixture.evaluation["selectedSha256"])

    def tearDown(self):
        self.fixture.tearDown()

    def variant(self, directory, content, source_hash):
        root = self.root / directory
        path = root / self.key
        path.parent.mkdir(parents=True)
        path.write_bytes(content)
        entry = {"objectKey": self.key, "sourcePath": self.key, "dbImagePath": "/" + self.key,
                 "bytes": len(content), "sha256": hashlib.sha256(content).hexdigest(),
                 "contentType": "image/webp", "width": 941, "height": 1672, "inSeed": True,
                 "sourcePngSha256": source_hash}
        manifest = root / "webp-manifest.json"
        manifest.write_text(json.dumps([entry]))
        return manifest

    def args(self, *extra):
        return ["--root", str(self.root), "--english-name", "japchae", "--manifest", str(self.manifest), *extra]

    def test_create_plan_and_cli_publish_only_webp_preserving_png(self):
        before = self.fixture.final.read_bytes()
        plan = webp.prepare(self.root, "japchae", None, self.manifest)
        self.assertEqual(self.key, plan["entry"]["objectKey"])
        self.assertEqual("image/webp", plan["entry"]["contentType"])
        self.assertEqual(0, webp.main(self.args()))
        def upload(entries, root, *rest):
            self.assertEqual([self.key], [item["objectKey"] for item in entries])
            self.assertEqual(b"current-webp", (root / self.key).read_bytes())
            return {"uploaded": 1}
        with patch.object(webp.upload, "upload", side_effect=upload):
            self.assertEqual(0, webp.main(self.args("--apply", "--bucket", BUCKET, "--base-url", BASE_URL)))
        self.assertEqual(before, self.fixture.final.read_bytes())

    def test_wrong_source_hash_missing_variant_and_tamper_rejected(self):
        entry = json.loads(self.manifest.read_text())[0]
        for value in [{**entry, "sourcePngSha256": "wrong"},
                      {**entry, "objectKey": "assets/images/foods/webp-v1/other.webp"}]:
            self.manifest.write_text(json.dumps([value]))
            with self.assertRaises((ValueError, OSError)):
                webp.prepare(self.root, "japchae", None, self.manifest)
        self.manifest.write_text(json.dumps([entry]))
        (self.manifest.parent / self.key).write_bytes(b"changed")
        self.assertEqual(1, webp.main(self.args()))

    def test_replace_links_approved_previous_png_to_actual_previous_webp_hash(self):
        self.fixture.regeneration()
        previous = self.variant("previous", b"old-webp", self.fixture.previous)
        with self.assertRaises(ValueError):
            webp.prepare(self.root, "japchae", "test", self.manifest)
        wrong = self.variant("wrong", b"old-webp", "b" * 64)
        with self.assertRaises(ValueError):
            webp.prepare(self.root, "japchae", "test", self.manifest, wrong)
        plan = webp.prepare(self.root, "japchae", "test", self.manifest, previous)
        self.assertEqual(hashlib.sha256(b"old-webp").hexdigest(), plan["expectedPreviousSha256"])
        aws = original.FakeReplacementAws(plan)
        with patch.object(webp.upload, "verify_delivery"):
            webp.publication.replace(plan, self.manifest.parent / self.key, BUCKET, BASE_URL,
                                     "DIST1", self.fixture.journal, aws)
        put = next(args for _, operation, args in aws.calls if operation == "put-object")
        self.assertEqual("image/webp", put[put.index("--content-type") + 1])
        self.assertEqual(self.key, put[put.index("--key") + 1])
        with patch.object(webp.publication, "replace", return_value={"verified": 1}) as replacement:
            args = self.args("--request-id", "test", "--previous-manifest", str(previous),
                             "--apply", "--bucket", BUCKET, "--base-url", BASE_URL, "--distribution-id", "DIST1")
            self.assertEqual(0, webp.main(args))
            replacement.assert_called_once()

    def test_apply_missing_target_and_changed_snapshot_fail(self):
        self.assertEqual(1, webp.main(self.args("--apply")))
        def tamper(source, target):
            Path(target).write_bytes(b"changed")
        with patch.object(webp.shutil, "copyfile", side_effect=tamper), patch.object(webp.upload, "upload") as upload:
            self.assertEqual(1, webp.main(self.args("--apply", "--bucket", BUCKET, "--base-url", BASE_URL)))
            upload.assert_not_called()

    def test_replacement_journal_symlink_rejected_before_remote_write(self):
        self.fixture.regeneration()
        previous = self.variant("previous", b"old-webp", self.fixture.previous)
        directory = self.root / "artifacts/food-image-publication"
        directory.symlink_to(self.fixture.review, target_is_directory=True)
        with patch.object(webp.publication, "replace") as replace:
            self.assertEqual(1, webp.main(self.args("--request-id", "test", "--previous-manifest", str(previous),
                "--apply", "--bucket", BUCKET, "--base-url", BASE_URL, "--distribution-id", "DIST1")))
            replace.assert_not_called()

    def test_cli_entrypoint_defaults_to_dry_run(self):
        args = [str(Path(webp.__file__)), *self.args()]
        with patch.object(sys, "argv", args), self.assertRaises(SystemExit) as result:
            runpy.run_path(str(Path(webp.__file__)), run_name="__main__")
        self.assertEqual(0, result.exception.code)

    def test_replacement_journal_file_symlink_rejected_before_remote_write(self):
        self.fixture.regeneration()
        previous = self.variant("previous", b"old-webp", self.fixture.previous)
        journal = self.root / "artifacts/food-image-publication/japchae-test-webp.jsonl"
        journal.parent.mkdir(parents=True)
        journal.symlink_to(self.fixture.final)
        before = self.fixture.final.read_bytes()
        with patch.object(webp.publication, "replace") as replace:
            self.assertEqual(1, webp.main(self.args("--request-id", "test", "--previous-manifest", str(previous),
                "--apply", "--bucket", BUCKET, "--base-url", BASE_URL, "--distribution-id", "DIST1")))
            replace.assert_not_called()
        self.assertEqual(before, self.fixture.final.read_bytes())


if __name__ == "__main__":
    unittest.main()
