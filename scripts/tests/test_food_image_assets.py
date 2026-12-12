import json
import hashlib
import subprocess
import struct
import tempfile
import unittest
import zlib
from pathlib import Path

import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from food_image_assets import (  # noqa: E402
    EXPECTED_HEIGHT,
    EXPECTED_WIDTH,
    build_review_plan,
    build_prompt,
    load_foods,
    missing_foods,
    validate_images,
    validate_review,
)


class FoodImageAssetsTest(unittest.TestCase):
    def setUp(self):
        self.temporary_directory = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary_directory.name)
        self.seed_directory = self.root / "seed"
        self.image_directory = self.root / "images"
        self.seed_directory.mkdir()
        self.image_directory.mkdir()
        (self.seed_directory / "kr.json").write_text(
            json.dumps(
                {
                    "cuisineType": "KR",
                    "foods": [
                        {
                            "name": "잡채",
                            "englishName": "japchae",
                            "category": "NOODLES",
                            "shortDescription": "채소와 당면을 볶은 요리",
                            "description": "한국의 대표적인 잔치 음식입니다.",
                        }
                    ],
                },
                ensure_ascii=False,
            ),
            encoding="utf-8",
        )

    def tearDown(self):
        self.temporary_directory.cleanup()

    def test_missing_food_and_prompt_are_derived_from_seed(self):
        foods = load_foods(self.seed_directory)

        self.assertEqual(["japchae"], [food.english_name for food in foods])
        self.assertEqual(foods, missing_foods(foods, self.image_directory))
        self.assertIn('한국 음식 "잡채"(japchae)', build_prompt(foods[0]))

    def test_japanese_prompt_uses_recipe_and_local_rules(self):
        from dataclasses import replace
        food = replace(load_foods(self.seed_directory)[0], cuisine_type="JP",
                       name="치킨난반", tags=("FRIED",),
                       recipe={"steps": ["닭가슴살에 달걀물을 입혀 튀깁니다."]})
        prompt = build_prompt(food)
        self.assertIn('일본 음식 "치킨난반"', prompt)
        self.assertIn("일식 메뉴", prompt)
        self.assertNotIn("한국 음식", prompt)
        self.assertIn("닭가슴살", prompt)
        self.assertIn("근섬유", prompt)
        self.assertIn("튀김옷", prompt)

    def test_valid_image_satisfies_asset_contract(self):
        foods = load_foods(self.seed_directory)
        write_png(self.image_directory / "japchae.png", EXPECTED_WIDTH, EXPECTED_HEIGHT)

        self.assertEqual([], validate_images(foods, self.image_directory))

    def test_invalid_image_size_is_reported(self):
        foods = load_foods(self.seed_directory)
        write_png(self.image_directory / "japchae.png", 100, 100)

        self.assertIn("잘못된 크기", validate_images(foods, self.image_directory)[0])

    def test_review_plan_contains_three_strategies_and_approved_references(self):
        food = load_foods(self.seed_directory)[0]
        reference_directory = self.root / "references"
        review_directory = self.root / "reviews"
        food_reference_directory = reference_directory / "japchae"
        food_reference_directory.mkdir(parents=True)
        write_png(food_reference_directory / "subject.png", 10, 10)

        plan = build_review_plan(
            food,
            self.image_directory,
            reference_directory,
            review_directory,
        )

        self.assertEqual(3, len(plan["candidates"]))
        self.assertEqual(
            [str(food_reference_directory / "subject.png")], plan["referencePaths"]
        )
        self.assertEqual(
            str(review_directory / "japchae" / "evaluation.json"),
            plan["evaluationPath"],
        )

    def test_versioned_review_checks_evidence_and_fatal_defects(self):
        food = load_foods(self.seed_directory)[0]
        root = self.root / "reviews"
        folder = root / food.english_name
        folder.mkdir(parents=True)
        rules = build_review_plan(food, self.image_directory, self.root, root)["rules"]
        spec = dict(englishName=food.english_name, rulesVersion=rules["version"],
                    appearance="당면", plating="접시", mustContain=["당면"],
                    mustNotContain=["국물"], acceptanceThresholds=rules["acceptanceThresholds"].copy())
        candidates = []
        for index, letter in enumerate("abc"):
            name = f"candidate-{letter}.png"
            write_png(folder / name, EXPECTED_WIDTH, EXPECTED_HEIGHT, bytes([index, 0, 0]))
            candidates.append(dict(file=name, foodIdentity=5, ingredientAccuracy=5,
                                   textureRealism=5, shapeVariation=4, lightingRealism=5,
                                   composition=5, artificiality=1, fatalDefects=[],
                                   reasons=["당면의 반투명한 결"], decision="REJECT"))
        (folder / "rules-snapshot.json").write_text(json.dumps(rules))
        (folder / "prompt.json").write_text(json.dumps({c["file"]: c["file"] for c in candidates}))
        doc = dict(referenceAvailable=False, candidates=candidates, selected=None)
        def check():
            (folder / "visual-spec.json").write_text(json.dumps(spec))
            (folder / "evaluation.json").write_text(json.dumps(doc))
            return validate_review(food, root, self.image_directory, expected_rules=rules)

        self.assertIn("모든 이미지 후보", check()[0])
        data = (folder / candidates[0]["file"]).read_bytes()
        (self.image_directory / food.filename).write_bytes(data)
        candidates[0]["decision"] = "APPROVE"
        doc.update(selected=candidates[0]["file"], selectedSha256=hashlib.sha256(data).hexdigest())
        self.assertEqual([], check())
        candidates[0]["textureRealism"] = 3
        self.assertIn("기준 미달", check()[0])
        candidates[0]["textureRealism"] = 5
        candidates[0]["artificiality"] = 3
        self.assertIn("기준을 초과", check()[0])
        candidates[0]["artificiality"] = 1
        candidates[0]["fatalDefects"] = ["physics"]
        self.assertIn("치명적", check()[0])
        candidates[0]["fatalDefects"] = []
        spec["acceptanceThresholds"]["foodIdentity"] = 1
        self.assertIn("승인 기준", check()[0])
        spec["acceptanceThresholds"]["foodIdentity"] = 4
        other = folder / candidates[1]["file"]
        other.write_bytes(data)
        self.assertIn("중복", check()[0])
        other.unlink()
        self.assertIn("누락", check()[0])

    def test_valid_review_requires_selected_candidate_to_match_final_image(self):
        food = load_foods(self.seed_directory)[0]
        review_directory = self.root / "reviews"
        food_review_directory = review_directory / "japchae"
        food_review_directory.mkdir(parents=True)
        visual_spec = {
            "englishName": "japchae",
            "appearance": {"surface": "윤기 있는 당면"},
            "plating": {"container": "접시"},
            "mustContain": ["당면"],
            "mustNotContain": ["국물"],
            "acceptanceThresholds": {
                "foodIdentity": 4,
                "ingredientAccuracy": 4,
                "textureRealism": 4,
                "shapeVariation": 4,
                "lightingRealism": 4,
                "composition": 4,
                "maximumArtificiality": 2,
            },
        }
        (food_review_directory / "visual-spec.json").write_text(
            json.dumps(visual_spec, ensure_ascii=False), encoding="utf-8"
        )
        candidates = []
        for candidate_id in ("a", "b", "c"):
            filename = f"candidate-{candidate_id}.png"
            write_png(food_review_directory / filename, EXPECTED_WIDTH, EXPECTED_HEIGHT)
            candidates.append(
                {
                    "file": filename,
                    "foodIdentity": 5,
                    "ingredientAccuracy": 5,
                    "textureRealism": 4,
                    "shapeVariation": 4,
                    "lightingRealism": 5,
                    "composition": 5,
                    "artificiality": 2,
                    "decision": "APPROVE" if candidate_id == "b" else "REJECT",
                    "reasons": ["테스트 평가 근거"],
                }
            )
        (food_review_directory / "evaluation.json").write_text(
            json.dumps(
                {
                    "referenceAvailable": False,
                    "candidates": candidates,
                    "selected": "candidate-b.png",
                    "selectedSha256": hashlib.sha256(
                        (food_review_directory / "candidate-b.png").read_bytes()
                    ).hexdigest(),
                },
                ensure_ascii=False,
            ),
            encoding="utf-8",
        )
        self.image_directory.joinpath("japchae.png").write_bytes(
            (food_review_directory / "candidate-b.png").read_bytes()
        )

        self.assertEqual(
            [], validate_review(food, review_directory, self.image_directory)
        )

        write_png(self.image_directory / "japchae.png", 100, 100)
        self.assertIn(
            "선택 후보 해시와 일치하지 않습니다",
            validate_review(food, review_directory, self.image_directory)[0],
        )

    def test_regeneration_request_uses_human_approval_before_replacement(self):
        requests_file = self.root / "requests.json"
        review_directory = self.root / "reviews"
        current_path = self.image_directory / "japchae.png"
        write_png(current_path, EXPECTED_WIDTH, EXPECTED_HEIGHT, b"\x10\x10\x10")
        original_digest = hashlib.sha256(current_path.read_bytes()).hexdigest()

        request_result = self.run_cli(
            "request-regeneration",
            "--english-name",
            "japchae",
            "--reason",
            "당면 질감 개선",
            "--instruction",
            "투명한 당면 표현",
            requests_file=requests_file,
            review_directory=review_directory,
        )
        request = json.loads(request_result.stdout)
        self.assertEqual("REQUESTED", request["status"])
        self.assertEqual(original_digest, request["currentImageSha256"])

        plan_result = self.run_cli(
            "regeneration-plans",
            requests_file=requests_file,
            review_directory=review_directory,
        )
        plan = json.loads(plan_result.stdout)
        self.assertEqual("GENERATE", plan["action"])

        request_review_directory = Path(plan["reviewDirectory"])
        request_review_directory.mkdir(parents=True)
        self.assertEqual(request["rules"], plan["rules"])
        Path(plan["rulesSnapshotPath"]).write_text(json.dumps(plan["rules"]))
        Path(plan["promptPath"]).write_text(json.dumps({
            Path(c["path"]).name: c["focus"] for c in plan["candidates"]
        }))
        (request_review_directory / "visual-spec.json").write_text(
            json.dumps(
                {
                    "englishName": "japchae",
                    "rulesVersion": plan["rules"]["version"],
                    "acceptanceThresholds": {
                        "foodIdentity": 4,
                        "ingredientAccuracy": 4,
                        "textureRealism": 4,
                        "shapeVariation": 4,
                        "lightingRealism": 4,
                        "composition": 4,
                        "maximumArtificiality": 2,
                    },
                },
                ensure_ascii=False,
            ),
            encoding="utf-8",
        )
        candidates = []
        for index, candidate_id in enumerate(("a", "b", "c"), start=1):
            filename = f"candidate-{candidate_id}.png"
            write_png(
                request_review_directory / filename,
                EXPECTED_WIDTH,
                EXPECTED_HEIGHT,
                bytes((index, index, index)),
            )
            candidates.append(
                {
                    "file": filename,
                    "foodIdentity": 5,
                    "ingredientAccuracy": 5,
                    "textureRealism": 5,
                    "shapeVariation": 5,
                    "lightingRealism": 5,
                    "composition": 5,
                    "artificiality": 1,
                    "fatalDefects": [],
                    "decision": "APPROVE" if candidate_id == "b" else "REJECT",
                    "reasons": ["테스트 평가"],
                }
            )
        selected_path = request_review_directory / "candidate-b.png"
        evaluation = {
            "referenceAvailable": False,
            "candidates": [
                {
                    "file": "current",
                    "foodIdentity": 4,
                    "ingredientAccuracy": 4,
                    "textureRealism": 3,
                    "shapeVariation": 3,
                    "lightingRealism": 4,
                    "composition": 4,
                    "artificiality": 3,
                    "decision": "REJECT",
                    "reasons": ["기존 이미지 개선 필요"],
                },
                *candidates,
            ],
            "selected": "candidate-b.png",
            "selectedSha256": hashlib.sha256(selected_path.read_bytes()).hexdigest(),
        }
        (request_review_directory / "evaluation.json").write_text(
            json.dumps(evaluation, ensure_ascii=False), encoding="utf-8"
        )

        ready = json.loads(
            self.run_cli(
                "mark-regeneration-ready",
                "--english-name",
                "japchae",
                requests_file=requests_file,
                review_directory=review_directory,
            ).stdout
        )
        self.assertEqual("CANDIDATES_READY", ready["status"])
        self.assertEqual(original_digest, hashlib.sha256(current_path.read_bytes()).hexdigest())

        approved = json.loads(
            self.run_cli(
                "approve-regeneration",
                "--english-name",
                "japchae",
                requests_file=requests_file,
                review_directory=review_directory,
            ).stdout
        )
        self.assertEqual("APPROVED", approved["status"])
        self.assertEqual(original_digest, hashlib.sha256(current_path.read_bytes()).hexdigest())

        completed = json.loads(
            self.run_cli(
                "apply-regeneration",
                "--english-name",
                "japchae",
                requests_file=requests_file,
                review_directory=review_directory,
            ).stdout
        )
        self.assertEqual("COMPLETED", completed["status"])
        self.assertEqual(selected_path.read_bytes(), current_path.read_bytes())

    def test_approve_new_image_applies_requested_candidate_only_when_final_missing(self):
        requests_file = self.root / "requests.json"
        review_directory = self.root / "reviews"
        food_review_directory = review_directory / "japchae"
        food_review_directory.mkdir(parents=True)
        (food_review_directory / "visual-spec.json").write_text(
            json.dumps(
                {
                    "englishName": "japchae",
                    "appearance": {"surface": "투명한 당면"},
                    "plating": {"container": "접시"},
                    "mustContain": ["당면"],
                    "mustNotContain": ["국물"],
                    "acceptanceThresholds": {
                        "foodIdentity": 4,
                        "ingredientAccuracy": 4,
                        "textureRealism": 4,
                        "shapeVariation": 4,
                        "lightingRealism": 4,
                        "composition": 4,
                        "maximumArtificiality": 2,
                    },
                },
                ensure_ascii=False,
            ),
            encoding="utf-8",
        )
        candidates = []
        for index, candidate_id in enumerate(("a", "b", "c"), start=1):
            filename = f"candidate-{candidate_id}.png"
            write_png(
                food_review_directory / filename,
                EXPECTED_WIDTH,
                EXPECTED_HEIGHT,
                bytes((index, index, index)),
            )
            candidates.append(
                {
                    "file": filename,
                    "foodIdentity": 5,
                    "ingredientAccuracy": 5,
                    "textureRealism": 4,
                    "shapeVariation": 4,
                    "lightingRealism": 5,
                    "composition": 5,
                    "artificiality": 2,
                    "decision": "REJECT",
                    "reasons": ["사람 검토 대기"],
                }
            )
        (food_review_directory / "evaluation.json").write_text(
            json.dumps(
                {"referenceAvailable": False, "candidates": candidates},
                ensure_ascii=False,
            ),
            encoding="utf-8",
        )

        result = json.loads(
            self.run_cli(
                "approve-new-image",
                "--english-name",
                "japchae",
                "--candidate",
                "a",
                requests_file=requests_file,
                review_directory=review_directory,
            ).stdout
        )

        final_path = self.image_directory / "japchae.png"
        self.assertEqual("candidate-a.png", result["selected"])
        self.assertEqual(
            (food_review_directory / "candidate-a.png").read_bytes(),
            final_path.read_bytes(),
        )
        evaluation = json.loads(
            (food_review_directory / "evaluation.json").read_text(encoding="utf-8")
        )
        self.assertEqual("candidate-a.png", evaluation["selected"])
        self.assertTrue(evaluation["humanApproval"])

        duplicate = self.run_cli(
            "approve-new-image",
            "--english-name",
            "japchae",
            "--candidate",
            "a",
            requests_file=requests_file,
            review_directory=review_directory,
            check=False,
        )
        self.assertEqual(2, duplicate.returncode)
        self.assertIn("이미 존재", duplicate.stderr)

    def test_regeneration_plan_stops_when_current_image_changed(self):
        requests_file = self.root / "requests.json"
        review_directory = self.root / "reviews"
        current_path = self.image_directory / "japchae.png"
        write_png(current_path, EXPECTED_WIDTH, EXPECTED_HEIGHT, b"\x10\x10\x10")
        self.run_cli(
            "request-regeneration",
            "--english-name",
            "japchae",
            "--reason",
            "질감 개선",
            requests_file=requests_file,
            review_directory=review_directory,
        )
        write_png(current_path, EXPECTED_WIDTH, EXPECTED_HEIGHT, b"\x20\x20\x20")

        result = self.run_cli(
            "regeneration-plans",
            requests_file=requests_file,
            review_directory=review_directory,
            check=False,
        )

        self.assertEqual(2, result.returncode)
        self.assertIn("현재 이미지가 변경", result.stderr)

    def run_cli(
        self,
        command: str,
        *arguments: str,
        requests_file: Path,
        review_directory: Path,
        check: bool = True,
    ) -> subprocess.CompletedProcess:
        return subprocess.run(
            [
                sys.executable,
                str(Path(__file__).resolve().parents[1] / "food_image_assets.py"),
                command,
                "--seed-directory",
                str(self.seed_directory),
                "--image-directory",
                str(self.image_directory),
                "--requests-file",
                str(requests_file),
                "--review-directory",
                str(review_directory),
                *arguments,
            ],
            check=check,
            capture_output=True,
            text=True,
        )


def write_png(
    path: Path, width: int, height: int, color: bytes = b"\x00\x00\x00"
) -> None:
    row = b"\x00" + color * width
    raw = row * height
    path.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + png_chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
        + png_chunk(b"IDAT", zlib.compress(raw))
        + png_chunk(b"IEND", b"")
    )


def png_chunk(chunk_type: bytes, data: bytes) -> bytes:
    return (
        struct.pack(">I", len(data))
        + chunk_type
        + data
        + struct.pack(">I", zlib.crc32(chunk_type + data) & 0xFFFFFFFF)
    )


if __name__ == "__main__":
    unittest.main()
