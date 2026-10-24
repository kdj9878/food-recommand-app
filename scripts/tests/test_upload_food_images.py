import contextlib
import hashlib
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import URLError

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import upload_food_images as images


BUCKET = "recommend-food-food-images-dev-test000-000000000000"
BASE_URL = "https://example123.cloudfront.net"


def metadata(entry):
    return {"ContentLength": entry["bytes"], "ChecksumSHA256": images.checksum(entry),
            "ContentType": entry["contentType"], "CacheControl": images.CACHE_CONTROL,
            "ServerSideEncryption": "AES256"}


class FakeAws:
    def __init__(self, entries):
        self.entries = {e["objectKey"]: e for e in entries}
        self.identity = {"Account": "000000000000", "Arn": "arn:aws:iam::000000000000:user/test"}
        self.objects = {}
        self.calls = []
        self.put_error = None
        self.race_metadata = None

    def call(self, service, operation, *args):
        self.calls.append((service, operation, args))
        if operation == "get-caller-identity":
            return self.identity
        if operation == "list-objects-v2":
            assert args[args.index("--prefix") + 1] == images.PREFIX
            return {"Contents": [{"Key": key} for key in self.objects]}
        key = args[args.index("--key") + 1]
        assert args[args.index("--expected-bucket-owner") + 1] == "000000000000"
        if operation == "put-object":
            assert args[args.index("--if-none-match") + 1] == "*"
            body = Path(args[args.index("--body") + 1]).read_bytes()
            assert hashlib.sha256(body).hexdigest() == self.entries[key]["sha256"]
            assert args[args.index("--checksum-sha256") + 1] == images.checksum(self.entries[key])
            assert args[args.index("--cache-control") + 1] == images.CACHE_CONTROL
            if self.race_metadata is not None:
                self.objects[key] = self.race_metadata
            if self.put_error:
                raise images.AwsError(operation, self.put_error)
            self.objects[key] = metadata(self.entries[key])
            return {}
        if operation == "head-object":
            return self.objects[key]
        raise AssertionError(operation)

    def puts(self):
        return [call for call in self.calls if call[1] == "put-object"]


class UploadFoodImagesTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.path = self.root / "assets/images/foods/webp-v1/kimchi-jeon.webp"
        self.path.parent.mkdir(parents=True)
        self.content = b"fixed-test-image-content"
        self.path.write_bytes(self.content)
        self.entry = {"objectKey": "assets/images/foods/webp-v1/kimchi-jeon.webp",
                      "sourcePath": "assets/images/foods/webp-v1/kimchi-jeon.webp",
                      "dbImagePath": "/assets/images/foods/webp-v1/kimchi-jeon.webp",
                      "bytes": len(self.content), "sha256": hashlib.sha256(self.content).hexdigest(),
                      "width": 941, "height": 1672, "inSeed": True, "contentType": "image/webp"}
        self.manifest = self.root / "manifest.json"
        self.write_manifest([self.entry])
        self.aws = FakeAws([self.entry])
        self.stdout = io.StringIO()
        self.stderr = io.StringIO()
        self.stack = contextlib.ExitStack()
        self.stack.enter_context(contextlib.redirect_stdout(self.stdout))
        self.stack.enter_context(contextlib.redirect_stderr(self.stderr))

    def tearDown(self):
        self.stack.close()
        self.temp.cleanup()

    def write_manifest(self, value):
        self.manifest.write_text(json.dumps(value))

    def test_webp_variant_uses_webp_key_metadata_and_conditional_upload(self):
        key = "assets/images/foods/webp-v1/kimchi-jeon.webp"
        path = self.root / key
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(self.content)
        self.entry.update(objectKey=key, sourcePath=key, dbImagePath="/" + key, contentType="image/webp")
        self.write_manifest([self.entry])
        self.aws = FakeAws([self.entry])
        entries = images.load_manifest(self.manifest, self.root)
        self.assertEqual("image/webp", entries[0]["contentType"])
        self.upload()
        args = self.aws.puts()[0][2]
        self.assertEqual("image/webp", args[args.index("--content-type") + 1])

    def test_png_and_invalid_webp_keys_rejected_before_any_aws_call(self):
        for entries in [[], [{**self.entry, "contentType": "image/png"}],
                        [{**self.entry, "objectKey": "assets/images/foods/test.png"}]]:
            with self.subTest(entries=entries), self.assertRaises(images.UploadError):
                images.upload(entries, self.root, BUCKET, BASE_URL, self.aws)
        self.assertEqual([], self.aws.calls)

    def upload(self):
        with patch.object(images, "urlopen", side_effect=self.response):
            return images.upload([self.entry], self.root, BUCKET, BASE_URL, self.aws)

    def response(self, *args, **kwargs):
        response = io.BytesIO(self.content)
        response.status = 200
        return response

    def run_main(self, *args):
        return images.main(["--manifest", str(self.manifest), "--source-root", str(self.root), *args])

    def test_dry_run_checks_sources_without_aws_or_network(self):
        with patch.object(images.AwsCli, "call", side_effect=AssertionError("AWS called")):
            self.assertEqual(0, self.run_main())
        self.assertEqual({"mode": "dry-run", "objects": 1, "bytes": len(self.content)}, json.loads(self.stdout.getvalue()))

    def test_upload_checks_snapshot_and_remote_metadata_and_delivers_bytes(self):
        result = self.upload()
        self.assertEqual({"uploaded": 1, "reused": 0, "verified": 1,
                          "bytes": len(self.content), "unlistedRemoteKeys": 0}, result)
        self.assertEqual(1, len(self.aws.puts()))

    def test_identical_existing_object_is_reused_without_put(self):
        self.aws.objects[self.entry["objectKey"]] = metadata(self.entry)
        self.aws.objects[images.PREFIX + "extra.png"] = {}
        result = self.upload()
        self.assertEqual(1, result["reused"])
        self.assertEqual(1, result["unlistedRemoteKeys"])
        self.assertEqual([], self.aws.puts())

    def test_existing_checksum_size_or_metadata_mismatch_stops_before_any_put(self):
        for field in ("ChecksumSHA256", "ContentLength", "ContentType", "CacheControl", "ServerSideEncryption"):
            with self.subTest(field=field):
                self.aws.objects[self.entry["objectKey"]] = {**metadata(self.entry), field: "wrong"}
                with self.assertRaises(images.UploadError):
                    self.upload()
                self.assertEqual([], self.aws.puts())

    def test_same_content_created_concurrently_is_verified_and_reused(self):
        for code in ("412", "PreconditionFailed"):
            with self.subTest(code=code):
                self.aws.objects.clear()
                self.aws.put_error = code
                self.aws.race_metadata = metadata(self.entry)
                self.assertEqual(1, self.upload()["reused"])

    def test_different_concurrent_object_or_aws_failure_stops(self):
        self.aws.put_error = "412"
        self.aws.race_metadata = {**metadata(self.entry), "ChecksumSHA256": "wrong"}
        with self.assertRaises(images.UploadError):
            self.upload()
        self.aws.objects.clear()
        self.aws.put_error = "AccessDenied"
        with self.assertRaises(images.AwsError):
            self.upload()

    def test_root_wrong_owner_or_missing_identity_cannot_upload(self):
        for identity in ({"Account": "000000000000", "Arn": "arn:aws:iam::000000000000:root"},
                         {"Account": "111111111111", "Arn": "test"}, {"Account": "000000000000"}):
            with self.subTest(identity=identity):
                self.aws.identity = identity
                with self.assertRaises(images.UploadError):
                    self.upload()
                self.assertEqual([], self.aws.puts())

    def test_prod_bucket_or_untrusted_url_rejected_before_aws(self):
        for bucket, url in ((BUCKET.replace("-dev-", "-prod-"), BASE_URL),
                            (BUCKET, "https://example.org")):
            with self.assertRaises(images.UploadError):
                images.upload([self.entry], self.root, bucket, url, self.aws)
        self.assertEqual([], self.aws.calls)

    def test_source_changed_during_snapshot_stops_before_put(self):
        def changed(source, target):
            target.write_bytes(b"changed")
        with patch.object(images.shutil, "copyfile", side_effect=changed):
            with self.assertRaises(images.UploadError):
                self.upload()
        self.assertEqual([], self.aws.puts())

    def test_invalid_manifest_shapes_keys_duplicates_and_contracts(self):
        bad = [None, [], {}, [None], [{**self.entry, "objectKey": "../escape.png"}],
               [{**self.entry, "objectKey": None}], [self.entry, self.entry]]
        changes = {"sourcePath": "outside.png", "dbImagePath": "wrong", "contentType": "text/plain",
                   "inSeed": False, "width": 1, "bytes": True, "sha256": "invalid"}
        bad += [[{**self.entry, k: v}] for k, v in changes.items()]
        for value in bad:
            with self.subTest(value=value):
                self.write_manifest(value)
                with self.assertRaises(images.UploadError):
                    images.load_manifest(self.manifest, self.root)

    def test_missing_changed_sized_or_directory_source_rejected(self):
        self.path.write_bytes(b"x" * len(self.content))
        with self.assertRaises(images.UploadError):
            images.load_manifest(self.manifest, self.root)
        self.path.write_bytes(b"short")
        with self.assertRaises(images.UploadError):
            images.load_manifest(self.manifest, self.root)
        self.path.unlink()
        self.path.mkdir()
        with self.assertRaises(images.UploadError):
            images.load_manifest(self.manifest, self.root)

    def test_symlink_file_or_parent_rejected(self):
        self.path.unlink()
        target = self.root / "copy.png"
        target.write_bytes(self.content)
        self.path.symlink_to(target)
        with self.assertRaises(images.UploadError):
            images.load_manifest(self.manifest, self.root)
        self.path.unlink()
        self.path.parent.rmdir()
        target_dir = self.root / "elsewhere"
        target_dir.mkdir()
        (target_dir / self.path.name).write_bytes(self.content)
        self.path.parent.symlink_to(target_dir, target_is_directory=True)
        with self.assertRaises(images.UploadError):
            images.load_manifest(self.manifest, self.root)

    def test_url_origin_contract(self):
        self.assertEqual(BASE_URL, images.validate_base_url(BASE_URL + "/"))
        for value in ("http://example123.cloudfront.net", BASE_URL + "/x", BASE_URL + "?x=1",
                      BASE_URL + "#x", "https://user@example123.cloudfront.net", "https:///missing"):
            with self.subTest(value=value), self.assertRaises(images.UploadError):
                images.validate_base_url(value)

    def test_delivery_status_overflow_wrong_hash_truncation_and_network_failure(self):
        for status, content in ((500, self.content), (200, self.content + b"extra"),
                                (200, b"x" * len(self.content)), (200, b"short")):
            response = io.BytesIO(content)
            response.status = status
            with patch.object(images, "urlopen", return_value=response), self.assertRaises(images.UploadError):
                images.verify_delivery(BASE_URL, self.entry)
        with patch.object(images, "urlopen", side_effect=URLError("sensitive-url")), self.assertRaises(images.UploadError):
            images.verify_delivery(BASE_URL, self.entry)

    def test_apply_cli_success_and_missing_options(self):
        self.assertEqual(1, self.run_main("--apply"))
        with patch.object(images, "AwsCli", return_value=self.aws), patch.object(images, "urlopen", side_effect=self.response):
            self.assertEqual(0, self.run_main("--apply", "--bucket", BUCKET, "--base-url", BASE_URL))

    def test_cli_masks_raw_filesystem_json_and_process_errors(self):
        for error in (OSError("sensitive-path"), json.JSONDecodeError("secret", "secret", 0),
                      subprocess.TimeoutExpired("secret-arguments", 1)):
            with patch.object(images, "load_manifest", side_effect=error):
                self.assertEqual(1, self.run_main())
        self.assertNotIn("secret", self.stderr.getvalue())
        self.assertNotIn("sensitive-path", self.stderr.getvalue())

    def test_aws_cli_contract_and_error_redaction(self):
        result = subprocess.CompletedProcess([], 0, '{"ok": true}', "")
        with patch.object(images.subprocess, "run", return_value=result) as run:
            self.assertEqual({"ok": True}, images.AwsCli().call("sts", "get-caller-identity"))
            self.assertNotIn("shell", run.call_args.kwargs)
            self.assertIn("--no-cli-pager", run.call_args.args[0])
        for message, code in (("An error occurred (412) secret-identifier", "412"), ("secret-cli-error", "CLI_ERROR")):
            with patch.object(images.subprocess, "run", return_value=subprocess.CompletedProcess([], 1, "", message)):
                with self.assertRaises(images.AwsError) as raised:
                    images.AwsCli().call("s3api", "put-object")
                self.assertEqual(code, raised.exception.code)
                self.assertNotIn("secret", str(raised.exception))
        with patch.object(images.subprocess, "run", return_value=subprocess.CompletedProcess([], 0, "not-json", "")):
            with self.assertRaises(images.UploadError):
                images.AwsCli().call("s3api", "head-object")


if __name__ == "__main__":
    unittest.main()
