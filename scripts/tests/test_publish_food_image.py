import base64
import contextlib
import copy
import io
import json
import runpy
import shutil
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import publish_food_image as publish
import upload_food_images as upload
from test_food_image_assets import write_png, png_chunk
from test_upload_food_images import BUCKET, BASE_URL, metadata


class FakeReplacementAws:
    def __init__(self, plan):
        self.plan = plan
        self.calls = []
        self.previous = {"ChecksumSHA256": base64.b64encode(bytes.fromhex(plan["expectedPreviousSha256"])).decode(),
                         "VersionId": "old-version", "ETag": '"old-etag"'}
        self.backup = copy.deepcopy(self.previous)
        self.domain = BASE_URL.removeprefix("https://")
        self.origin = BUCKET + ".s3.ap-northeast-2.amazonaws.com"
        self.versioning = "Enabled"
        self.status = "Completed"
        self.error = None

    def call(self, service, operation, *arguments):
        self.calls.append((service, operation, arguments))
        if operation == "get-caller-identity":
            return {"Account": "000000000000", "Arn": "arn:aws:iam::000000000000:user/test"}
        if operation == "get-distribution":
            return {"Distribution": {"DomainName": self.domain,
                    "DistributionConfig": {"Origins": {"Items": [{"DomainName": self.origin}]}}}}
        if operation == "get-bucket-versioning":
            return {"Status": self.versioning}
        if operation == "head-object":
            return self.backup if "--version-id" in arguments else self.previous
        if operation == "put-object":
            assert arguments[arguments.index("--if-match") + 1] == '"old-etag"'
            assert arguments[arguments.index("--checksum-sha256") + 1] == upload.checksum(self.plan["entry"])
            if self.error:
                raise self.error
            self.previous = metadata(self.plan["entry"])
            return {"VersionId": "new-version"}
        if operation == "create-invalidation":
            batch = json.loads(arguments[arguments.index("--invalidation-batch") + 1])
            assert batch["Paths"] == {"Quantity": 1, "Items": ["/" + self.plan["entry"]["objectKey"]]}
            return {"Invalidation": {"Id": "test-invalidation"}}
        if operation == "get-invalidation":
            return {"Invalidation": {"Status": self.status}}
        raise AssertionError(operation)


class PublishFoodImageTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name).resolve()
        seed = self.root / "seed/cuisines"
        seed.mkdir(parents=True)
        (seed / "kr.json").write_text(json.dumps({"cuisineType": "KR", "foods": [{
            "name": "잡채", "englishName": "japchae", "category": "NOODLE",
            "shortDescription": "당면", "description": "채소와 당면"}]}))
        self.review = self.root / "artifacts/food-image-review/japchae"
        self.review.mkdir(parents=True)
        thresholds = {field: 4 for field in publish.assets.SCORE_FIELDS[:-1]}
        thresholds["maximumArtificiality"] = 2
        self.visual = {"englishName": "japchae", "appearance": "당면", "plating": "접시",
                       "mustContain": ["채소"], "mustNotContain": ["국물"], "acceptanceThresholds": thresholds}
        self.evaluation = {"referenceAvailable": False, "candidates": [], "selected": "candidate-a.png"}
        for name in "abc":
            path = self.review / f"candidate-{name}.png"
            write_png(path, 941, 1672)
            self.evaluation["candidates"].append({"file": path.name, **{field: 5 for field in publish.assets.SCORE_FIELDS[:-1]},
                                                "artificiality": 1, "decision": "APPROVE", "reasons": ["선택 근거"]})
        self.evaluation["selectedSha256"] = publish.assets.file_digest(self.review / "candidate-a.png")
        self.save_review()
        self.final = self.root / "assets/images/foods/japchae.png"
        self.final.parent.mkdir(parents=True)
        shutil.copyfile(self.review / "candidate-a.png", self.final)
        self.previous = "a" * 64
        self.journal = self.root / "artifacts/food-image-publication/japchae-test.jsonl"
        self.output = io.StringIO()
        self.stack = contextlib.ExitStack()
        self.stack.enter_context(contextlib.redirect_stdout(self.output))
        self.stack.enter_context(contextlib.redirect_stderr(self.output))

    def tearDown(self):
        self.stack.close()
        self.temp.cleanup()

    def save_review(self):
        (self.review / "visual-spec.json").write_text(json.dumps(self.visual))
        (self.review / "evaluation.json").write_text(json.dumps(self.evaluation))

    def regeneration(self):
        target = self.review / "regeneration-test"
        target.mkdir()
        for path in self.review.iterdir():
            if path.is_file():
                shutil.copyfile(path, target / path.name)
        self.review = target
        self.evaluation["candidates"].append({"file": "current", **{field: 4 for field in publish.assets.SCORE_FIELDS[:-1]},
                                              "artificiality": 2, "decision": "REJECT", "reasons": ["개선 전"]})
        self.save_review()
        self.request = {"englishName": "japchae", "requestId": "test", "status": "COMPLETED",
                        "approvedAt": "2026-10-23T00:00:00Z", "selected": "candidate-a.png",
                        "selectedSha256": self.evaluation["selectedSha256"], "finalImageSha256": self.evaluation["selectedSha256"],
                        "currentImageSha256": self.previous}
        self.save_requests()
        return publish.prepare(self.root, "japchae", "test")

    def save_requests(self, requests=None):
        (self.root / "seed/food-image-regeneration-requests.json").write_text(json.dumps(
            {"version": 1, "requests": requests if requests is not None else [self.request]}))

    def main(self, *args):
        return publish.main(["--root", str(self.root), "--english-name", "japchae", *args])

    def replace(self, plan, aws):
        with patch.object(upload, "verify_delivery") as delivery:
            result = publish.replace(plan, self.final, BUCKET, BASE_URL, "TESTDIST", self.journal, aws)
            delivery.assert_called_once_with(BASE_URL, plan["entry"])
            return result

    def test_new_dry_run_validates_approval_without_network(self):
        with patch.object(upload.AwsCli, "call", side_effect=AssertionError("network")):
            self.assertEqual(0, self.main())
        plan = json.loads(self.output.getvalue())
        self.assertEqual("create", plan["mode"])
        self.assertEqual("/assets/images/foods/japchae.png", plan["entry"]["dbImagePath"])

    def test_new_apply_reuses_conditional_upload_with_frozen_source(self):
        def apply(entries, root, *args):
            self.assertEqual(self.final.read_bytes(), (root / entries[0]["sourcePath"]).read_bytes())
            self.assertNotEqual(root, self.root)
            return {"verified": 1}
        with patch.object(upload, "upload", side_effect=apply) as action:
            self.assertEqual(0, self.main("--apply", "--bucket", BUCKET, "--base-url", BASE_URL))
            action.assert_called_once()

    def test_required_apply_options_and_no_network_on_invalid_inputs(self):
        self.regeneration()
        with patch.object(upload.AwsCli, "call", side_effect=AssertionError("network")):
            self.assertEqual(1, self.main("--apply"))
            self.assertEqual(1, self.main("--request-id", "test", "--apply", "--bucket", BUCKET, "--base-url", BASE_URL))

    def test_missing_or_low_quality_review_and_changed_final_are_rejected(self):
        self.evaluation["candidates"][0]["foodIdentity"] = 1
        self.save_review()
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", None)
        self.evaluation["candidates"][0]["foodIdentity"] = 5
        self.save_review()
        self.final.write_bytes(b"changed")
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", None)
        (self.review / "evaluation.json").unlink()
        self.assertEqual(1, self.main())

    def test_candidate_traversal_and_symlinks_are_rejected(self):
        for selected in ["../outside.png", "current", "not-candidate.png"]:
            self.evaluation["selected"] = selected
            self.save_review()
            with self.assertRaises(ValueError):
                publish.prepare(self.root, "japchae", None)
        self.evaluation["selected"] = "candidate-a.png"
        self.save_review()
        candidate = self.review / "candidate-a.png"
        candidate.unlink()
        candidate.symlink_to(self.final)
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", None)

    def test_regeneration_requires_completed_human_approval_and_matching_hashes(self):
        self.regeneration()
        for key, value in [("status", "APPROVED"), ("approvedAt", None), ("currentImageSha256", "bad"),
                           ("selectedSha256", "b" * 64), ("finalImageSha256", "b" * 64), ("selected", "candidate-c.png")]:
            with self.subTest(key=key):
                original = self.request[key]
                self.request[key] = value
                self.save_requests()
                with self.assertRaises(ValueError):
                    publish.prepare(self.root, "japchae", "test")
                self.request[key] = original
        self.save_requests([])
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", "test")
        self.save_requests([None])
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", "test")
        with self.assertRaises(ValueError):
            publish.prepare(self.root, "japchae", "../test")

    def test_full_replacement_journals_version_before_put_and_resumes_without_rewriting(self):
        plan = self.regeneration()
        aws = FakeReplacementAws(plan)
        original = aws.call
        def call(service, operation, *args):
            if operation == "put-object":
                self.assertIn('"previousVersionId": "old-version"', self.journal.read_text())
            return original(service, operation, *args)
        aws.call = call
        self.assertEqual(1, self.replace(plan, aws)["verified"])
        self.replace(plan, aws)
        self.assertEqual(1, sum(op == "put-object" for _, op, _ in aws.calls))
        self.assertIn('"event": "verified"', self.journal.read_text())

    def test_replacement_rejects_wrong_distribution_versioning_or_remote_hash(self):
        plan = self.regeneration()
        for field, value in [("domain", "other.cloudfront.net"), ("origin", "other.s3.amazonaws.com"),
                             ("versioning", "Suspended"), ("previous", {}),
                             ("previous", {"ChecksumSHA256": upload.checksum(plan["entry"])}), ("backup", {})]:
            with self.subTest(field=field, value=value):
                aws = FakeReplacementAws(plan)
                setattr(aws, field, value)
                with self.assertRaises(ValueError):
                    self.replace(plan, aws)
                self.assertFalse(any(op == "put-object" for _, op, _ in aws.calls))
        aws = FakeReplacementAws(plan)
        aws.previous["VersionId"] = "null"
        with self.assertRaises(ValueError):
            self.replace(plan, aws)

    def test_conditional_write_failure_preserves_recovery_record_without_invalidation(self):
        plan = self.regeneration()
        aws = FakeReplacementAws(plan)
        aws.error = upload.AwsError("put-object", "PreconditionFailed")
        with self.assertRaises(upload.UploadError):
            self.replace(plan, aws)
        self.assertIn("old-version", self.journal.read_text())
        self.assertFalse(any(op == "create-invalidation" for _, op, _ in aws.calls))

    def test_pending_invalidation_stops_and_rerun_verifies_without_put(self):
        plan = self.regeneration()
        aws = FakeReplacementAws(plan)
        aws.status = "InProgress"
        with patch.object(publish.time, "sleep") as sleep:
            with self.assertRaises(ValueError):
                self.replace(plan, aws)
            self.assertEqual(30, sleep.call_count)
        aws.status = "Completed"
        self.replace(plan, aws)
        self.assertEqual(1, sum(op == "put-object" for _, op, _ in aws.calls))

    def test_cli_replace_and_journal_symlink_protection(self):
        self.regeneration()
        args = ["--request-id", "test", "--apply", "--bucket", BUCKET, "--base-url", BASE_URL,
                "--distribution-id", "TESTDIST"]
        with patch.object(publish, "replace", return_value={"verified": 1}) as action:
            self.assertEqual(0, self.main(*args))
            action.assert_called_once()
            directory = self.root / "artifacts/food-image-publication"
            directory.symlink_to(self.review, target_is_directory=True)
            self.assertEqual(1, self.main(*args))
            self.assertEqual(1, action.call_count)

    def test_png_crc_truncation_and_header_validation(self):
        original = self.final.read_bytes()
        for data in [b"not png", original[:-3], original + b"trailing", original[:35] + original[35:40],
                     publish.assets.PNG_SIGNATURE, publish.assets.PNG_SIGNATURE + png_chunk(b"IEND", b"")]:
            self.final.write_bytes(data)
            with self.assertRaises(ValueError):
                publish.validate_png(self.final)
        corrupted = bytearray(original)
        corrupted[45] ^= 1
        self.final.write_bytes(corrupted)
        with self.assertRaises(ValueError):
            publish.validate_png(self.final)

    def test_invalid_files_and_malformed_evaluation_fail_without_remote_calls(self):
        with self.assertRaises(ValueError):
            publish.safe_file(self.review, self.root)
        with tempfile.TemporaryDirectory() as outside:
            path = Path(outside) / "outside.png"
            path.write_bytes(b"outside")
            with self.assertRaises(ValueError):
                publish.safe_file(path, self.root)
        original = copy.deepcopy(self.evaluation)
        for value in [[], {**original, "candidates": None}, {**original, "candidates": ["bad"]},
                      {**original, "selected": None}, {**original, "candidates": [{"file": "../bad.png"}]}]:
            (self.review / "evaluation.json").write_text(json.dumps(value))
            self.assertEqual(1, self.main())
        self.evaluation = original
        self.save_review()
        (self.review / "candidate-c.png").unlink()
        self.assertEqual(1, self.main())

    def test_regeneration_rejects_malformed_evaluation_and_late_source_changes(self):
        self.regeneration()
        evaluation_path = self.review / "evaluation.json"
        evaluation_path.write_text("[]")
        self.assertEqual(1, self.main("--request-id", "test"))
        self.save_review()
        validate = publish.assets.validate_regeneration_evaluation
        def change_final(*args):
            result = validate(*args)
            write_png(self.final, 941, 1672, b"\x01\x02\x03")
            return result
        with patch.object(publish.assets, "validate_regeneration_evaluation", side_effect=change_final):
            self.assertEqual(1, self.main("--request-id", "test"))
        shutil.copyfile(self.review / "candidate-a.png", self.final)
        def change_candidate(*args):
            result = validate(*args)
            write_png(self.review / "candidate-a.png", 941, 1672, b"\x01\x02\x03")
            return result
        with patch.object(publish.assets, "validate_regeneration_evaluation", side_effect=change_candidate):
            self.assertEqual(1, self.main("--request-id", "test"))

    def test_snapshot_race_and_journal_file_symlink_are_rejected(self):
        with patch.object(upload, "digest", return_value="changed"), patch.object(upload, "upload") as action:
            self.assertEqual(1, self.main("--apply", "--bucket", BUCKET, "--base-url", BASE_URL))
            action.assert_not_called()
        self.regeneration()
        self.journal.parent.mkdir(parents=True)
        self.journal.symlink_to(self.final)
        with patch.object(publish, "replace") as action:
            self.assertEqual(1, self.main("--request-id", "test", "--apply", "--bucket", BUCKET,
                                        "--base-url", BASE_URL, "--distribution-id", "TESTDIST"))
            action.assert_not_called()

    def test_invalid_distribution_id_does_not_write(self):
        plan = self.regeneration()
        aws = FakeReplacementAws(plan)
        with self.assertRaises(ValueError):
            publish.replace(plan, self.final, BUCKET, BASE_URL, "../invalid", self.journal, aws)
        self.assertFalse(any(op == "put-object" for _, op, _ in aws.calls))

    def test_corrupt_recovery_history_aborts_before_write(self):
        plan = self.regeneration()
        aws = FakeReplacementAws(plan)
        self.journal.parent.mkdir(parents=True)
        for line in ["not json", "[]"]:
            self.journal.write_text(line + "\n")
            with self.assertRaises(ValueError):
                self.replace(plan, aws)
        self.assertFalse(any(op == "put-object" for _, op, _ in aws.calls))

    def test_script_entrypoints_default_to_dry_run(self):
        script = Path(publish.__file__)
        args = [str(script), "--root", str(self.root), "--english-name", "japchae"]
        with patch.object(sys, "argv", args), self.assertRaises(SystemExit) as result:
            runpy.run_path(str(script), run_name="__main__")
        self.assertEqual(0, result.exception.code)
        entry = publish.prepare(self.root, "japchae", None)["entry"]
        manifest = self.root / "manifest.json"
        manifest.write_text(json.dumps([entry]))
        script = Path(upload.__file__)
        args = [str(script), "--manifest", str(manifest), "--source-root", str(self.root)]
        with patch.object(sys, "argv", args), self.assertRaises(SystemExit) as result:
            runpy.run_path(str(script), run_name="__main__")
        self.assertEqual(0, result.exception.code)
        write_png(self.final, 1, 1)
        with self.assertRaises(ValueError):
            publish.validate_png(self.final)


if __name__ == "__main__":
    unittest.main()
