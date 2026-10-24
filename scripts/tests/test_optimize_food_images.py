import contextlib
import hashlib
import io
import json
from pathlib import Path
import random
import runpy
import sys
import tempfile
import unittest
from unittest.mock import patch

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import optimize_food_images as images


class OptimizeFoodImagesTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.key = "assets/images/foods/test-food.png"
        self.source = self.root / self.key
        self.source.parent.mkdir(parents=True)
        Image.frombytes("RGB", (941, 1672), random.Random(1).randbytes(941 * 1672 * 3)).save(self.source)
        self.before = self.source.read_bytes()
        self.entry = {"sourcePath": self.key, "objectKey": self.key, "dbImagePath": "/" + self.key,
                      "bytes": len(self.before), "sha256": hashlib.sha256(self.before).hexdigest(),
                      "width": 941, "height": 1672, "inSeed": True, "contentType": "image/png"}
        self.manifest = self.root / "manifest.json"
        self.manifest.write_text(json.dumps([self.entry]))
        self.output = self.root / "output"

    def tearDown(self):
        self.temp.cleanup()

    def test_original_preserved_webp_decodes_and_upload_manifest_matches(self):
        summary = images.optimize(self.manifest, self.root, self.output)
        entries = images.upload.load_manifest(self.output / "webp-manifest.json", self.output)
        self.assertEqual(self.before, self.source.read_bytes())
        self.assertEqual(1, summary["images"])
        self.assertGreater(summary["reductionPercent"], 0)
        self.assertEqual("image/webp", entries[0]["contentType"])
        self.assertEqual(self.entry["sha256"], entries[0]["sourcePngSha256"])
        with Image.open(self.output / entries[0]["objectKey"]) as result:
            result.load()
            self.assertEqual((941, 1672), result.size)
            self.assertEqual("WEBP", result.format)
        with self.assertRaises(FileExistsError):
            images.optimize(self.manifest, self.root, self.output)

    def test_changed_original_fails_before_output_creation(self):
        self.source.write_bytes(b"changed")
        with self.assertRaises(images.upload.UploadError):
            images.optimize(self.manifest, self.root, self.output)
        self.assertFalse(self.output.exists())

    def test_missing_webp_encoder_rejected(self):
        with patch.object(images.features, "check", return_value=False), self.assertRaises(ValueError):
            images.optimize(self.manifest, self.root, self.output)

    def test_invalid_pixels_and_no_size_reduction_are_rejected(self):
        for size, message in [((20, 20), "정적"), ((941, 1672), "작은")]:
            with self.subTest(size=size):
                Image.new("RGB", size, "red").save(self.source)
                self.entry.update(bytes=self.source.stat().st_size, sha256=images.upload.digest(self.source))
                self.manifest.write_text(json.dumps([self.entry]))
                output = self.root / str(size[0])
                # 작은 고해상도 PNG보다 큰 WebP를 강제로 만들어 크기 방어 검사
                if size == (941, 1672):
                    encoded = io.BytesIO()
                    Image.new("RGB", size, "red").save(encoded, "WEBP")
                    payload = encoded.getvalue() + b"\0" * 100000
                    with patch.object(images.Image.Image, "save", side_effect=lambda target, **kw: target.write(payload)), self.assertRaisesRegex(ValueError, message):
                        images.optimize(self.manifest, self.root, output)
                else:
                    with self.assertRaisesRegex(ValueError, message):
                        images.optimize(self.manifest, self.root, output)

    def test_cli_failure_returns_nonzero(self):
        with contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(1, images.main(["--manifest", str(self.root / "absent"),
                                             "--output-root", str(self.output)]))

    def test_non_png_manifest_rejected_without_output(self):
        key = "assets/images/foods/webp-v1/test-food.webp"
        path = self.root / key
        path.parent.mkdir(parents=True)
        path.write_bytes(self.before)
        entry = {**self.entry, "sourcePath": key, "objectKey": key,
                 "dbImagePath": "/" + key, "contentType": "image/webp"}
        self.manifest.write_text(json.dumps([entry]))
        with self.assertRaisesRegex(ValueError, "PNG 원본"):
            images.optimize(self.manifest, self.root, self.output)
        self.assertFalse(self.output.exists())

    def test_encoder_wrong_format_and_concurrent_source_change_fail(self):
        with patch.object(images.Image.Image, "save", side_effect=lambda target, **kw: target.write(self.before)):
            with self.assertRaisesRegex(ValueError, "디코딩"):
                images.optimize(self.manifest, self.root, self.output)
        encoded = io.BytesIO()
        Image.new("RGB", (941, 1672), "red").save(encoded, "WEBP")
        def change_source(target, **kwargs):
            target.write(encoded.getvalue())
            self.source.write_bytes(b"changed during encode")
        with patch.object(images.Image.Image, "save", side_effect=change_source):
            with self.assertRaisesRegex(ValueError, "변환 중"):
                images.optimize(self.manifest, self.root, self.root / "second")

    def test_cli_entrypoint_produces_verified_manifest(self):
        args = [str(Path(images.__file__)), "--manifest", str(self.manifest),
                "--source-root", str(self.root), "--output-root", str(self.output)]
        with patch.object(sys, "argv", args), contextlib.redirect_stdout(io.StringIO()):
            with self.assertRaises(SystemExit) as result:
                runpy.run_path(str(Path(images.__file__)), run_name="__main__")
        self.assertEqual(0, result.exception.code)
        self.assertTrue((self.output / "webp-manifest.json").is_file())


if __name__ == "__main__":
    unittest.main()
