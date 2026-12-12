#!/usr/bin/env python3
"""음식 시드와 이미지 에셋 사이의 계약을 검사하고 생성 프롬프트를 만든다."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
import struct
import sys
from datetime import datetime, timezone
from dataclasses import dataclass
from pathlib import Path
from uuid import uuid4


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_SEED_DIRECTORY = ROOT / "seed" / "cuisines"
DEFAULT_IMAGE_DIRECTORY = ROOT / "assets" / "images" / "foods"
DEFAULT_REFERENCE_DIRECTORY = ROOT / "assets" / "images" / "food-references"
DEFAULT_REVIEW_DIRECTORY = ROOT / "artifacts" / "food-image-review"
DEFAULT_REGENERATION_REQUESTS_FILE = ROOT / "seed" / "food-image-regeneration-requests.json"
EXPECTED_WIDTH = 941
EXPECTED_HEIGHT = 1672
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
ENGLISH_NAME_PATTERN = re.compile(r"^[a-z0-9]+(?:-[a-z0-9]+)*$")
REFERENCE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp"}
SCORE_FIELDS = (
    "foodIdentity",
    "ingredientAccuracy",
    "textureRealism",
    "shapeVariation",
    "lightingRealism",
    "composition",
    "artificiality",
)
CANDIDATE_STRATEGIES = (
    ("a", "음식 정체성, 실제 재료와 해부학적 형태 정확성 우선"),
    ("b", "자연스러운 식당 촬영, 광학적 초점과 조명 현실성 우선"),
    ("c", "표면 질감, 조각별 색상과 형태의 불규칙성 우선"),
)
ACTIVE_REGENERATION_STATUSES = {
    "REQUESTED",
    "CANDIDATES_READY",
    "APPROVED",
    "REVIEW_REQUIRED",
}


@dataclass(frozen=True)
class Food:
    """이미지 생성에 필요한 음식 시드 값."""

    cuisine_type: str
    name: str
    english_name: str
    category: str
    short_description: str
    description: str
    tags: tuple[str, ...] = ()
    recipe: dict | None = None

    @property
    def filename(self) -> str:
        """백엔드 이미지 URL 계약과 동일한 파일명."""

        return f"{self.english_name}.png"


def load_foods(seed_directory: Path) -> list[Food]:
    """[seed_directory]의 요리 유형별 시드를 읽고 기본 계약을 검증."""

    foods: list[Food] = []
    seen_english_names: set[str] = set()
    for seed_path in sorted(seed_directory.glob("*.json")):
        with seed_path.open(encoding="utf-8") as file:
            document = json.load(file)
        cuisine_type = required_text(document, "cuisineType", seed_path)
        if seed_path.stem != cuisine_type.lower():
            raise ValueError(
                f"{seed_path}: 파일명은 cuisineType의 소문자 값이어야 합니다."
            )
        for index, value in enumerate(document.get("foods", [])):
            location = Path(f"{seed_path}#foods[{index}]")
            english_name = required_text(value, "englishName", location)
            if not ENGLISH_NAME_PATTERN.fullmatch(english_name):
                raise ValueError(f"{location}: 잘못된 englishName: {english_name}")
            if english_name in seen_english_names:
                raise ValueError(f"{location}: 중복 englishName: {english_name}")
            seen_english_names.add(english_name)
            foods.append(
                Food(
                    cuisine_type=cuisine_type,
                    name=required_text(value, "name", location),
                    english_name=english_name,
                    category=required_text(value, "category", location),
                    short_description=required_text(
                        value, "shortDescription", location
                    ),
                    description=required_text(value, "description", location),
                    tags=tuple(value.get("tags", [])),
                    recipe=value.get("aiRecipe"),
                )
            )
    if not foods:
        raise ValueError(f"음식 시드를 찾을 수 없습니다: {seed_directory}")
    return foods


def required_text(value: dict, field: str, location: Path) -> str:
    """필수 문자열 필드의 공백을 정리한 값."""

    result = value.get(field)
    if not isinstance(result, str) or not result.strip():
        raise ValueError(f"{location}: 필수 문자열 필드 누락: {field}")
    return result.strip()


def missing_foods(foods: list[Food], image_directory: Path) -> list[Food]:
    """대응하는 PNG가 아직 없는 음식 목록."""

    return [food for food in foods if not (image_directory / food.filename).is_file()]


def image_rules(food: Food) -> dict:
    """현재 음식에 적용할 규칙만 추려 생성 시점의 사본을 만든다."""
    path = Path(__file__).with_name("food_image_rules.json")
    rules = json.loads(path.read_text(encoding="utf-8"))
    rules["cuisine"] = rules.pop("cuisines").get(food.cuisine_type, food.cuisine_type)
    plating = rules.pop("plating").get(food.cuisine_type)
    if plating:
        rules["style"].append(plating)
    context = " ".join((food.name, food.short_description, food.description, *food.tags,
                        json.dumps(food.recipe, ensure_ascii=False)))
    rules["details"] = [rule for pattern, rule in rules["details"].items()
                        if re.search(pattern, context)]
    return rules


def build_prompt(food: Food, rules: dict | None = None) -> str:
    """음식 데이터와 적용 규칙을 조합한 공통 촬영 지시."""
    rules = rules or image_rules(food)
    lines = [
        "Use case: photorealistic-natural",
        f'Primary request: {rules["cuisine"]} "{food.name}"({food.english_name})의 사실적인 음식 사진',
        f"Subject: {food.short_description}. {food.description}",
        f"태그: {', '.join(food.tags)}",
    ]
    if food.recipe:
        lines.append("조리 데이터: " + json.dumps(food.recipe, ensure_ascii=False))
    return "\n".join([*lines, *rules["style"], *rules["details"],
                      "금지: " + " / ".join(rules["fatalDefects"].values())])


def quality_plan(food: Food, directory: Path, rules: dict | None = None) -> dict:
    rules = rules or image_rules(food)
    return {
        "rules": rules,
        "rulesSnapshotPath": str(directory / "rules-snapshot.json"),
        "promptPath": str(directory / "prompt.json"),
        "reviewInstructions": (
            "rulesSnapshotPath가 없을 때만 rules를 그대로 저장하고 visual-spec.json에 rulesVersion과 "
            "acceptanceThresholds를 복사한다. 후보별 실제 프롬프트를 파일명 키로 promptPath에 저장한다. "
            "각 후보를 열어 평가하고 fatalDefects에 결함 코드를 배열로 기록한다. 없으면 빈 배열, "
            "하나라도 있으면 점수와 관계없이 REJECT 처리한다."
        ),
        "basePrompt": build_prompt(food, rules),
    }


def reference_paths(food: Food, reference_directory: Path) -> list[Path]:
    """승인된 음식별 로컬 참고 이미지 목록."""

    directory = reference_directory / food.english_name
    if not directory.is_dir():
        return []
    return sorted(
        path
        for path in directory.iterdir()
        if path.is_file() and path.suffix.lower() in REFERENCE_EXTENSIONS
    )


def build_review_plan(
    food: Food,
    image_directory: Path,
    reference_directory: Path,
    review_directory: Path,
) -> dict:
    """다중 후보 생성과 사실성 검토에 사용할 경로 및 전략 계획."""

    food_review_directory = review_directory / food.english_name
    return {
        "englishName": food.english_name,
        "name": food.name,
        "cuisineType": food.cuisine_type,
        "category": food.category,
        "shortDescription": food.short_description,
        "description": food.description,
        **quality_plan(food, food_review_directory),
        "reviewDirectory": str(food_review_directory),
        "visualSpecPath": str(food_review_directory / "visual-spec.json"),
        "evaluationPath": str(food_review_directory / "evaluation.json"),
        "finalPath": str(image_directory / food.filename),
        "referencePaths": [
            str(path) for path in reference_paths(food, reference_directory)
        ],
        "candidates": [
            {
                "id": candidate_id,
                "path": str(food_review_directory / f"candidate-{candidate_id}.png"),
                "focus": focus,
            }
            for candidate_id, focus in CANDIDATE_STRATEGIES
        ],
    }


def load_regeneration_requests(path: Path) -> dict:
    """재생성 요청 문서를 읽고 최상위 계약을 검증."""

    if not path.is_file():
        return {"requests": []}
    with path.open(encoding="utf-8") as file:
        document = json.load(file)
    if not isinstance(document, dict) or not isinstance(document.get("requests"), list):
        raise ValueError(f"잘못된 재생성 요청 문서: {path}")
    return document


def save_regeneration_requests(path: Path, document: dict) -> None:
    """재생성 요청 문서를 같은 디렉터리에서 원자적으로 교체."""

    save_json_document(path, document)


def save_json_document(path: Path, document: dict) -> None:
    """JSON 문서를 같은 디렉터리에서 원자적으로 교체."""

    path.parent.mkdir(parents=True, exist_ok=True)
    temporary_path = path.with_name(f".{path.name}.tmp")
    temporary_path.write_text(
        json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    temporary_path.replace(path)


def approve_new_image_candidate(
    food: Food,
    candidate_id: str | None,
    review_directory: Path,
    image_directory: Path,
) -> dict:
    """검증을 통과한 신규 이미지 후보를 사람이 선택해 최종 경로에 반영."""

    if candidate_id not in {candidate[0] for candidate in CANDIDATE_STRATEGIES}:
        raise ValueError("--candidate는 a, b 또는 c 중 하나여야 합니다.")
    final_path = image_directory / food.filename
    if final_path.exists():
        raise ValueError("최종 이미지가 이미 존재합니다. 기존 이미지에는 재생성 요청을 사용합니다.")
    directory = review_directory / food.english_name
    visual_spec_path = directory / "visual-spec.json"
    evaluation_path = directory / "evaluation.json"
    errors: list[str] = []
    visual_spec = read_json_object(visual_spec_path, errors)
    evaluation = read_json_object(evaluation_path, errors)
    if visual_spec is None or evaluation is None:
        raise ValueError("; ".join(errors))
    thresholds = visual_spec.get("acceptanceThresholds")
    if not isinstance(thresholds, dict):
        raise ValueError("visual-spec.json의 acceptanceThresholds가 필요합니다.")
    filename = f"candidate-{candidate_id}.png"
    candidate_evaluation = next(
        (
            candidate
            for candidate in evaluation.get("candidates", [])
            if isinstance(candidate, dict) and candidate.get("file") == filename
        ),
        None,
    )
    if not isinstance(candidate_evaluation, dict):
        raise ValueError(f"evaluation.json에 후보 평가가 없습니다: {filename}")
    for score_field in SCORE_FIELDS:
        score = candidate_evaluation.get(score_field)
        if not isinstance(score, (int, float)) or isinstance(score, bool) or not 1 <= score <= 5:
            raise ValueError(f"{filename}의 {score_field} 점수는 1~5여야 합니다.")
    for score_field in SCORE_FIELDS[:-1]:
        if candidate_evaluation[score_field] < thresholds.get(score_field, 4):
            raise ValueError(f"{filename}의 {score_field} 점수가 승인 기준 미달입니다.")
    if candidate_evaluation["artificiality"] > thresholds.get("maximumArtificiality", 2):
        raise ValueError(f"{filename}의 artificiality 점수가 승인 기준을 초과합니다.")
    reasons = candidate_evaluation.get("reasons")
    if not isinstance(reasons, list) or not reasons:
        raise ValueError(f"{filename}에는 평가 reasons가 필요합니다.")
    candidate_path = directory / filename
    if not candidate_path.is_file():
        raise ValueError(f"후보 파일을 찾을 수 없습니다: {candidate_path}")
    width, height, color_type = read_png_metadata(candidate_path)
    if (width, height) != (EXPECTED_WIDTH, EXPECTED_HEIGHT) or color_type not in (2, 6):
        raise ValueError("선택 후보가 최종 PNG 규격을 만족하지 않습니다.")

    selected_sha256 = file_digest(candidate_path)
    approved_at = utc_timestamp()
    candidate_evaluation["decision"] = "APPROVE"
    candidate_evaluation["humanApproved"] = True
    evaluation["selected"] = filename
    evaluation["selectedSha256"] = selected_sha256
    evaluation["humanApproval"] = {
        "candidate": candidate_id,
        "approvedAt": approved_at,
    }

    original_evaluation = evaluation_path.read_bytes()
    temporary_final_path = final_path.with_name(f".{final_path.name}.tmp")
    final_path.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(candidate_path, temporary_final_path)
    try:
        save_json_document(evaluation_path, evaluation)
        temporary_final_path.replace(final_path)
        validation_errors = validate_review(food, review_directory, image_directory)
        if validation_errors:
            raise ValueError("; ".join(validation_errors))
    except Exception:
        if temporary_final_path.exists():
            temporary_final_path.unlink()
        if final_path.exists():
            final_path.unlink()
        evaluation_path.write_bytes(original_evaluation)
        raise
    return {
        "englishName": food.english_name,
        "selected": filename,
        "selectedSha256": selected_sha256,
        "finalPath": str(final_path),
        "approvedAt": approved_at,
    }


def workspace_file(value: str) -> tuple[Path, str]:
    """워크스페이스 내부의 기존 파일을 절대 경로와 상대 경로로 변환."""

    path = Path(value)
    resolved = (path if path.is_absolute() else ROOT / path).resolve()
    try:
        relative = resolved.relative_to(ROOT)
    except ValueError as error:
        raise ValueError(f"참고 이미지는 프로젝트 내부에 있어야 합니다: {value}") from error
    if not resolved.is_file():
        raise ValueError(f"참고 이미지 파일을 찾을 수 없습니다: {value}")
    if resolved.suffix.lower() not in REFERENCE_EXTENSIONS:
        raise ValueError(f"지원하지 않는 참고 이미지 형식: {value}")
    return resolved, str(relative)


def find_food(foods: list[Food], english_name: str | None) -> Food:
    """englishName에 해당하는 음식 반환."""

    if not english_name:
        raise ValueError("--english-name이 필요합니다.")
    for food in foods:
        if food.english_name == english_name:
            return food
    raise ValueError(f"알 수 없는 englishName: {english_name}")


def latest_active_request(document: dict, english_name: str) -> dict:
    """음식의 가장 최근 활성 재생성 요청 반환."""

    for request in reversed(document["requests"]):
        if (
            isinstance(request, dict)
            and request.get("englishName") == english_name
            and request.get("status") in ACTIVE_REGENERATION_STATUSES
        ):
            return request
    raise ValueError(f"활성 재생성 요청이 없습니다: {english_name}")


def regeneration_review_directory(request: dict, review_directory: Path) -> Path:
    """요청별 후보와 평가를 보관하는 디렉터리."""

    return (
        review_directory
        / request["englishName"]
        / f"regeneration-{request['requestId']}"
    )


def build_regeneration_plan(
    food: Food,
    request: dict,
    image_directory: Path,
    review_directory: Path,
) -> dict:
    """재생성 후보 생성 또는 승인 이미지 적용 계획."""

    directory = regeneration_review_directory(request, review_directory)
    base = {
        "requestId": request["requestId"],
        "englishName": food.english_name,
        "name": food.name,
        "status": request["status"],
        "reason": request["reason"],
        "instructions": request.get("instructions", []),
        "currentImagePath": str(image_directory / food.filename),
        "currentImageSha256": request["currentImageSha256"],
        "reviewDirectory": str(directory),
        "visualSpecPath": str(directory / "visual-spec.json"),
        "evaluationPath": str(directory / "evaluation.json"),
    }
    if request["status"] == "APPROVED":
        evaluation = read_json_object(directory / "evaluation.json", [])
        if evaluation is None:
            raise ValueError(f"승인 요청의 평가 파일을 찾을 수 없습니다: {food.english_name}")
        return {
            **base,
            "action": "APPLY",
            "selected": evaluation.get("selected"),
            "selectedSha256": evaluation.get("selectedSha256"),
        }
    return {
        **base,
        "action": "GENERATE",
        **quality_plan(food, directory, request.get("rules")),
        "referencePaths": [
            str(workspace_file(path)[0]) for path in request.get("referencePaths", [])
        ],
        "candidates": [
            {
                "id": candidate_id,
                "path": str(directory / f"candidate-{candidate_id}.png"),
                "focus": focus,
            }
            for candidate_id, focus in CANDIDATE_STRATEGIES
        ],
    }


def validate_regeneration_evaluation(request: dict, review_directory: Path) -> dict:
    """승인 전 평가와 선택 후보 파일 및 해시 검증."""

    directory = regeneration_review_directory(request, review_directory)
    errors: list[str] = []
    visual_spec = read_json_object(directory / "visual-spec.json", errors)
    evaluation = read_json_object(directory / "evaluation.json", errors)
    if visual_spec is None or evaluation is None:
        raise ValueError("; ".join(errors))
    thresholds = visual_spec.get("acceptanceThresholds")
    if not isinstance(thresholds, dict):
        raise ValueError("visual-spec.json의 acceptanceThresholds가 필요합니다.")
    validate_quality_files(directory, visual_spec, evaluation, errors,
                           expected_rules=request.get("rules"), regeneration=True)
    if errors:
        raise ValueError("; ".join(errors))
    candidates = evaluation.get("candidates")
    if not isinstance(candidates, list) or len(candidates) < 4:
        raise ValueError("재생성 평가는 current와 후보 A·B·C를 포함해야 합니다.")
    selected = evaluation.get("selected")
    selected_sha256 = evaluation.get("selectedSha256")
    for candidate in candidates:
        if not isinstance(candidate, dict):
            raise ValueError("재생성 후보 평가는 객체여야 합니다.")
        filename = candidate.get("file")
        if not isinstance(filename, str) or not filename:
            raise ValueError("모든 후보 평가에 file이 필요합니다.")
        for score_field in SCORE_FIELDS:
            score = candidate.get(score_field)
            if not isinstance(score, (int, float)) or isinstance(score, bool) or not 1 <= score <= 5:
                raise ValueError(f"{filename}의 {score_field} 점수는 1~5여야 합니다.")
        reasons = candidate.get("reasons")
        if not isinstance(reasons, list) or not reasons:
            raise ValueError(f"{filename}에는 평가 reasons가 필요합니다.")
    selected_evaluation = next(
        (
            candidate
            for candidate in candidates
            if isinstance(candidate, dict) and candidate.get("file") == selected
        ),
        None,
    )
    if not isinstance(selected_evaluation, dict) or selected_evaluation.get("decision") != "APPROVE":
        raise ValueError("승인 가능한 selected 후보가 없습니다.")
    if (
        not isinstance(selected, str)
        or selected == "current"
        or Path(selected).name != selected
        or Path(selected).suffix.lower() != ".png"
    ):
        raise ValueError("현재 이미지가 아닌 새 후보를 선택해야 합니다.")
    if not isinstance(selected_sha256, str) or not re.fullmatch(r"[0-9a-f]{64}", selected_sha256):
        raise ValueError("선택 후보의 selectedSha256이 필요합니다.")
    selected_path = directory / selected
    if not selected_path.is_file() or file_digest(selected_path) != selected_sha256:
        raise ValueError("선택 후보 파일과 selectedSha256이 일치하지 않습니다.")
    width, height, color_type = read_png_metadata(selected_path)
    if (width, height) != (EXPECTED_WIDTH, EXPECTED_HEIGHT) or color_type not in (2, 6):
        raise ValueError("선택 후보가 최종 PNG 규격을 만족하지 않습니다.")
    for score_field in SCORE_FIELDS[:-1]:
        minimum = thresholds.get(score_field, 4)
        if selected_evaluation[score_field] < minimum:
            raise ValueError(f"선택 후보의 {score_field} 점수가 승인 기준 미달입니다.")
    if selected_evaluation["artificiality"] > thresholds.get("maximumArtificiality", 2):
        raise ValueError("선택 후보의 artificiality 점수가 승인 기준을 초과합니다.")
    current_evaluation = next(
        (candidate for candidate in candidates if candidate.get("file") == "current"),
        None,
    )
    if current_evaluation is None:
        raise ValueError("재생성 평가에는 current 이미지 평가가 필요합니다.")
    selected_quality = sum(selected_evaluation[field] for field in SCORE_FIELDS[:-1]) - selected_evaluation["artificiality"]
    current_quality = sum(current_evaluation[field] for field in SCORE_FIELDS[:-1]) - current_evaluation["artificiality"]
    if selected_quality - current_quality < 2:
        raise ValueError("선택 후보가 현재 이미지보다 2점 이상 개선되지 않았습니다.")
    return evaluation


def ensure_current_image_unchanged(request: dict, image_directory: Path) -> Path:
    """요청 등록 이후 기존 최종 이미지가 바뀌지 않았는지 확인."""

    path = image_directory / f"{request['englishName']}.png"
    if not path.is_file() or file_digest(path) != request.get("currentImageSha256"):
        raise ValueError("요청 등록 이후 현재 이미지가 변경되어 작업을 중단합니다.")
    return path


def utc_timestamp() -> str:
    """재생성 요청 이력용 UTC ISO-8601 시각."""

    return datetime.now(timezone.utc).replace(microsecond=0).isoformat()


def read_png_metadata(path: Path) -> tuple[int, int, int]:
    """PNG IHDR에서 너비, 높이와 색상 형식 값을 읽음."""

    with path.open("rb") as file:
        header = file.read(29)
    if len(header) != 29 or header[:8] != PNG_SIGNATURE or header[12:16] != b"IHDR":
        raise ValueError("유효한 PNG 헤더가 아닙니다.")
    width, height = struct.unpack(">II", header[16:24])
    return width, height, header[25]


def validate_images(foods: list[Food], image_directory: Path) -> list[str]:
    """모든 음식 이미지의 존재 여부와 PNG 규격 오류 목록."""

    errors: list[str] = []
    for food in foods:
        path = image_directory / food.filename
        display_path = relative_or_absolute(path)
        if not path.is_file():
            errors.append(f"누락: {display_path}")
            continue
        try:
            width, height, color_type = read_png_metadata(path)
        except (OSError, ValueError) as error:
            errors.append(f"잘못된 PNG: {display_path} ({error})")
            continue
        if (width, height) != (EXPECTED_WIDTH, EXPECTED_HEIGHT):
            errors.append(
                f"잘못된 크기: {display_path} "
                f"({width}x{height}, 예상 {EXPECTED_WIDTH}x{EXPECTED_HEIGHT})"
            )
        if color_type not in (2, 6):
            errors.append(
                f"잘못된 색상 형식: {display_path} "
                f"(PNG color type {color_type}, 예상 RGB/RGBA)"
            )
    return errors


ALL_REJECTED = "모든 이미지 후보가 탈락했습니다."


def validate_quality_files(directory, spec, evaluation, errors, *, expected_rules=None, regeneration=False):
    """새 검토에만 스냅샷과 독립 후보 계약을 적용한다."""
    snapshot = directory / "rules-snapshot.json"
    if expected_rules is None and not snapshot.exists() and "rulesVersion" not in spec:
        return
    rules = read_json_object(snapshot, errors)
    prompts = read_json_object(directory / "prompt.json", errors)
    if rules is None or prompts is None:
        return
    if expected_rules is not None and rules != expected_rules:
        errors.append("생성 계획과 적용 규칙이 다릅니다.")
    if not rules.get("version") or spec.get("rulesVersion") != rules["version"]:
        errors.append("시각 명세의 규칙 버전이 일치하지 않습니다.")
    thresholds = rules.get("acceptanceThresholds")
    defects = rules.get("fatalDefects")
    if not isinstance(thresholds, dict) or thresholds != spec.get("acceptanceThresholds"):
        errors.append("시각 명세의 승인 기준이 적용 규칙과 다릅니다.")
    if not isinstance(defects, dict) or not defects:
        errors.append("치명적 결함 규칙이 없습니다.")
        return
    candidates = evaluation.get("candidates")
    if not isinstance(candidates, list):
        errors.append("후보 평가 목록이 필요합니다.")
        return
    expected = {f"candidate-{key}.png" for key, _ in CANDIDATE_STRATEGIES}
    if regeneration:
        expected.add("current")
    files = [item.get("file") for item in candidates if isinstance(item, dict)]
    if len(candidates) != len(expected) or not all(name in files for name in expected):
        errors.append("A/B/C 후보를 각각 한 번씩 평가해야 합니다.")
        return
    hashes = set()
    for item in candidates:
        name = item["file"]
        if name == "current":
            continue
        prompt = prompts.get(name)
        if not isinstance(prompt, str) or not prompt.strip():
            errors.append(f"{name}의 실제 생성 프롬프트가 없습니다.")
        fatal = item.get("fatalDefects")
        if not isinstance(fatal, list) or any(not isinstance(k, str) or k not in defects for k in fatal):
            errors.append(f"{name}의 fatalDefects 코드 목록을 확인하세요.")
        elif fatal and (item.get("decision") != "REJECT" or name == evaluation.get("selected")):
            errors.append(f"{name}에 치명적 결함이 있어 선택할 수 없습니다.")
        path = directory / name
        if not path.is_file():
            errors.append(f"후보 파일 누락: {name}")
            continue
        digest = file_digest(path)
        if digest in hashes:
            errors.append(f"동일한 이미지가 중복되었습니다: {name}")
        hashes.add(digest)
        if regeneration:
            width, height, color = read_png_metadata(path)
            if (width, height) != (EXPECTED_WIDTH, EXPECTED_HEIGHT) or color not in (2, 6):
                errors.append(f"{name}의 PNG 규격을 확인하세요.")


def validate_review(
    food: Food, review_directory: Path, image_directory: Path, *, expected_rules=None
) -> list[str]:
    """음식별 시각 명세, 후보 평가와 최종 선택 계약의 오류 목록."""

    errors: list[str] = []
    directory = review_directory / food.english_name
    visual_spec = read_json_object(directory / "visual-spec.json", errors)
    evaluation = read_json_object(directory / "evaluation.json", errors)
    if visual_spec is None or evaluation is None:
        return errors

    validate_quality_files(directory, visual_spec, evaluation, errors, expected_rules=expected_rules)
    if errors:
        return errors
    if visual_spec.get("englishName") != food.english_name:
        errors.append("visual-spec.json의 englishName이 음식과 일치하지 않습니다.")
    for field in (
        "appearance",
        "plating",
        "mustContain",
        "mustNotContain",
        "acceptanceThresholds",
    ):
        if not visual_spec.get(field):
            errors.append(f"visual-spec.json 필수 값 누락: {field}")
    thresholds = visual_spec.get("acceptanceThresholds", {})
    if not isinstance(thresholds, dict):
        return ["acceptanceThresholds는 객체여야 합니다."]
    for score_field in SCORE_FIELDS[:-1]:
        minimum = thresholds.get(score_field)
        if not isinstance(minimum, (int, float)) or isinstance(minimum, bool):
            errors.append(f"visual-spec.json 승인 기준 누락: {score_field}")
    maximum_artificiality = thresholds.get("maximumArtificiality")
    if not isinstance(maximum_artificiality, (int, float)) or isinstance(
        maximum_artificiality, bool
    ):
        errors.append("visual-spec.json 승인 기준 누락: maximumArtificiality")

    if not isinstance(evaluation.get("referenceAvailable"), bool):
        errors.append("evaluation.json의 referenceAvailable은 boolean이어야 합니다.")

    candidates = evaluation.get("candidates")
    if not isinstance(candidates, list) or len(candidates) < len(CANDIDATE_STRATEGIES):
        errors.append("evaluation.json에는 최소 3개 후보 평가가 필요합니다.")
        candidates = []
    evaluated_files: dict[str, dict] = {}
    for index, candidate in enumerate(candidates):
        if not isinstance(candidate, dict):
            errors.append(f"evaluation.json 후보 {index}가 객체가 아닙니다.")
            continue
        filename = candidate.get("file")
        if not isinstance(filename, str) or not filename:
            errors.append(f"evaluation.json 후보 {index}의 file이 비어 있습니다.")
            continue
        evaluated_files[filename] = candidate
        candidate_path = directory / filename
        if candidate_path.is_file():
            try:
                width, height, color_type = read_png_metadata(candidate_path)
                if (width, height) != (EXPECTED_WIDTH, EXPECTED_HEIGHT):
                    errors.append(f"{filename}의 이미지 크기가 계약과 다릅니다.")
                if color_type not in (2, 6):
                    errors.append(f"{filename}은 RGB 또는 RGBA PNG여야 합니다.")
            except (OSError, ValueError) as error:
                errors.append(f"{filename}은 유효한 PNG가 아닙니다: {error}")
        for score_field in SCORE_FIELDS:
            score = candidate.get(score_field)
            if not isinstance(score, (int, float)) or isinstance(score, bool) or not 1 <= score <= 5:
                errors.append(f"{filename}의 {score_field} 점수는 1~5여야 합니다.")
        if candidate.get("decision") not in ("APPROVE", "REJECT"):
            errors.append(f"{filename}의 decision은 APPROVE 또는 REJECT여야 합니다.")
        reasons = candidate.get("reasons")
        if not isinstance(reasons, list) or not reasons or not all(
            isinstance(reason, str) and reason.strip() for reason in reasons
        ):
            errors.append(f"{filename}에는 구체적인 reasons가 필요합니다.")

    selected = evaluation.get("selected")
    selected_sha256 = evaluation.get("selectedSha256")
    if (not errors and selected is None and selected_sha256 is None
            and all(item["decision"] == "REJECT" for item in candidates)):
        return [ALL_REJECTED]
    selected_evaluation = evaluated_files.get(selected) if isinstance(selected, str) else None
    if selected_evaluation is None:
        errors.append("evaluation.json의 selected가 평가 후보를 가리키지 않습니다.")
        return errors
    if selected_evaluation.get("decision") != "APPROVE":
        errors.append("선택 후보의 decision은 APPROVE여야 합니다.")
    if (
        not isinstance(selected_sha256, str)
        or not re.fullmatch(r"[0-9a-f]{64}", selected_sha256)
    ):
        errors.append("evaluation.json에는 선택 후보의 selectedSha256이 필요합니다.")
    for score_field in SCORE_FIELDS[:-1]:
        minimum = thresholds.get(score_field)
        score = selected_evaluation.get(score_field)
        if isinstance(minimum, (int, float)) and isinstance(score, (int, float)):
            if score < minimum:
                errors.append(f"선택 후보의 {score_field} 점수가 기준 미달입니다.")
    artificiality = selected_evaluation.get("artificiality")
    if isinstance(maximum_artificiality, (int, float)) and isinstance(
        artificiality, (int, float)
    ):
        if artificiality > maximum_artificiality:
            errors.append("선택 후보의 artificiality 점수가 기준을 초과합니다.")

    selected_path = directory / selected
    final_path = image_directory / food.filename
    if not final_path.is_file():
        errors.append(f"최종 이미지 누락: {relative_or_absolute(final_path)}")
    else:
        final_digest = file_digest(final_path)
        if isinstance(selected_sha256, str) and final_digest != selected_sha256:
            errors.append("최종 이미지가 evaluation.json의 선택 후보 해시와 일치하지 않습니다.")
        if selected_path.is_file() and file_digest(selected_path) != final_digest:
            errors.append("최종 이미지가 evaluation.json의 선택 후보와 일치하지 않습니다.")
    return errors


def read_json_object(path: Path, errors: list[str]) -> dict | None:
    """JSON 객체를 읽고 오류가 있으면 검증 목록에 추가."""

    try:
        with path.open(encoding="utf-8") as file:
            value = json.load(file)
    except (OSError, json.JSONDecodeError) as error:
        errors.append(f"검토 JSON을 읽을 수 없습니다: {relative_or_absolute(path)} ({error})")
        return None
    if not isinstance(value, dict):
        errors.append(f"검토 JSON은 객체여야 합니다: {relative_or_absolute(path)}")
        return None
    return value


def file_digest(path: Path) -> str:
    """최종 이미지와 선택 후보 비교를 위한 SHA-256."""

    digest = hashlib.sha256()
    with path.open("rb") as file:
        for chunk in iter(lambda: file.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def relative_or_absolute(path: Path) -> Path:
    """프로젝트 내부 경로는 상대 경로로, 외부 경로는 절대 경로로 표시."""

    try:
        return path.relative_to(ROOT)
    except ValueError:
        return path


def parser() -> argparse.ArgumentParser:
    """명령행 파서 구성."""

    result = argparse.ArgumentParser(description=__doc__)
    result.add_argument(
        "command",
        choices=(
            "missing",
            "prompts",
            "review-plans",
            "validate",
            "validate-review",
            "approve-new-image",
            "request-regeneration",
            "list-regeneration-requests",
            "regeneration-plans",
            "mark-regeneration-ready",
            "mark-regeneration-review-required",
            "approve-regeneration",
            "cancel-regeneration",
            "apply-regeneration",
        ),
        help="실행할 검사",
    )
    result.add_argument("--seed-directory", type=Path, default=DEFAULT_SEED_DIRECTORY)
    result.add_argument("--image-directory", type=Path, default=DEFAULT_IMAGE_DIRECTORY)
    result.add_argument(
        "--reference-directory", type=Path, default=DEFAULT_REFERENCE_DIRECTORY
    )
    result.add_argument("--review-directory", type=Path, default=DEFAULT_REVIEW_DIRECTORY)
    result.add_argument("--english-name")
    result.add_argument("--requests-file", type=Path, default=DEFAULT_REGENERATION_REQUESTS_FILE)
    result.add_argument("--reason")
    result.add_argument("--reference", action="append", default=[])
    result.add_argument("--instruction", action="append", default=[])
    result.add_argument("--candidate")
    return result


def main() -> int:
    """요청한 음식 이미지 검사 실행 후 실패 여부를 종료 코드로 전달."""

    arguments = parser().parse_args()
    try:
        foods = load_foods(arguments.seed_directory)
        missing = missing_foods(foods, arguments.image_directory)
        if arguments.command == "approve-new-image":
            food = find_food(foods, arguments.english_name)
            result = approve_new_image_candidate(
                food,
                arguments.candidate,
                arguments.review_directory,
                arguments.image_directory,
            )
            print(json.dumps(result, ensure_ascii=False))
            return 0
        if arguments.command == "request-regeneration":
            food = find_food(foods, arguments.english_name)
            if not arguments.reason or not arguments.reason.strip():
                raise ValueError("request-regeneration에는 --reason이 필요합니다.")
            current_image = arguments.image_directory / food.filename
            if not current_image.is_file():
                raise ValueError("기존 이미지가 없는 음식은 신규 이미지 자동화를 사용합니다.")
            document = load_regeneration_requests(arguments.requests_file)
            if any(
                isinstance(request, dict)
                and request.get("englishName") == food.english_name
                and request.get("status") in ACTIVE_REGENERATION_STATUSES
                for request in document["requests"]
            ):
                raise ValueError(f"이미 활성 재생성 요청이 있습니다: {food.english_name}")
            references = [
                workspace_file(reference)[1] for reference in arguments.reference
            ]
            request = {
                "requestId": uuid4().hex[:12],
                "englishName": food.english_name,
                "status": "REQUESTED",
                "rules": image_rules(food),
                "reason": arguments.reason.strip(),
                "referencePaths": references,
                "instructions": [
                    instruction.strip()
                    for instruction in arguments.instruction
                    if instruction.strip()
                ],
                "currentImageSha256": file_digest(current_image),
                "replacePolicy": "HUMAN_APPROVAL",
                "requestedAt": utc_timestamp(),
            }
            document["requests"].append(request)
            save_regeneration_requests(arguments.requests_file, document)
            print(json.dumps(request, ensure_ascii=False))
            return 0
        if arguments.command == "list-regeneration-requests":
            document = load_regeneration_requests(arguments.requests_file)
            for request in document["requests"]:
                if not arguments.english_name or request.get("englishName") == arguments.english_name:
                    print(json.dumps(request, ensure_ascii=False))
            return 0
        if arguments.command == "regeneration-plans":
            document = load_regeneration_requests(arguments.requests_file)
            foods_by_english_name = {food.english_name: food for food in foods}
            for request in document["requests"]:
                if not isinstance(request, dict) or request.get("status") not in (
                    "REQUESTED",
                    "APPROVED",
                ):
                    continue
                food = foods_by_english_name.get(request.get("englishName"))
                if food is None:
                    raise ValueError(
                        f"재생성 요청의 음식을 찾을 수 없습니다: {request.get('englishName')}"
                    )
                ensure_current_image_unchanged(request, arguments.image_directory)
                print(
                    json.dumps(
                        build_regeneration_plan(
                            food,
                            request,
                            arguments.image_directory,
                            arguments.review_directory,
                        ),
                        ensure_ascii=False,
                    )
                )
            return 0
        if arguments.command in (
            "mark-regeneration-ready",
            "mark-regeneration-review-required",
            "approve-regeneration",
            "cancel-regeneration",
            "apply-regeneration",
        ):
            food = find_food(foods, arguments.english_name)
            document = load_regeneration_requests(arguments.requests_file)
            request = latest_active_request(document, food.english_name)
            if arguments.command == "cancel-regeneration":
                request["status"] = "CANCELLED"
                request["cancelledAt"] = utc_timestamp()
                save_regeneration_requests(arguments.requests_file, document)
                print(json.dumps(request, ensure_ascii=False))
                return 0
            ensure_current_image_unchanged(request, arguments.image_directory)
            if arguments.command == "mark-regeneration-review-required":
                if request["status"] != "REQUESTED":
                    raise ValueError("REQUESTED 상태의 요청만 사람 검토 필요로 변경할 수 있습니다.")
                directory = regeneration_review_directory(
                    request, arguments.review_directory
                )
                if not (directory / "evaluation.json").is_file():
                    raise ValueError("사람 검토 필요 상태에는 evaluation.json이 필요합니다.")
                request["status"] = "REVIEW_REQUIRED"
                request["reviewRequiredAt"] = utc_timestamp()
                if arguments.reason and arguments.reason.strip():
                    request["reviewRequiredReason"] = arguments.reason.strip()
                save_regeneration_requests(arguments.requests_file, document)
                print(json.dumps(request, ensure_ascii=False))
                return 0
            if arguments.command == "mark-regeneration-ready":
                if request["status"] != "REQUESTED":
                    raise ValueError("REQUESTED 상태의 요청만 후보 준비 완료로 변경할 수 있습니다.")
                validate_regeneration_evaluation(request, arguments.review_directory)
                request["status"] = "CANDIDATES_READY"
                request["candidatesReadyAt"] = utc_timestamp()
                save_regeneration_requests(arguments.requests_file, document)
                print(json.dumps(request, ensure_ascii=False))
                return 0
            if arguments.command == "approve-regeneration":
                if request["status"] not in ("CANDIDATES_READY", "REVIEW_REQUIRED"):
                    raise ValueError("후보 준비가 끝난 요청만 승인할 수 있습니다.")
                evaluation = validate_regeneration_evaluation(
                    request, arguments.review_directory
                )
                request["status"] = "APPROVED"
                request["approvedAt"] = utc_timestamp()
                request["selected"] = evaluation["selected"]
                request["selectedSha256"] = evaluation["selectedSha256"]
                save_regeneration_requests(arguments.requests_file, document)
                print(json.dumps(request, ensure_ascii=False))
                return 0
            if request["status"] != "APPROVED":
                raise ValueError("APPROVED 상태의 요청만 최종 이미지에 적용할 수 있습니다.")
            evaluation = validate_regeneration_evaluation(
                request, arguments.review_directory
            )
            directory = regeneration_review_directory(request, arguments.review_directory)
            selected_path = directory / evaluation["selected"]
            final_path = arguments.image_directory / food.filename
            shutil.copyfile(selected_path, final_path)
            request["status"] = "COMPLETED"
            request["completedAt"] = utc_timestamp()
            request["finalImageSha256"] = file_digest(final_path)
            save_regeneration_requests(arguments.requests_file, document)
            print(json.dumps(request, ensure_ascii=False))
            return 0
        if arguments.command == "missing":
            for food in missing:
                print(food.filename)
            return 1 if missing else 0
        if arguments.command == "prompts":
            for food in missing:
                print(
                    json.dumps(
                        {
                            "englishName": food.english_name,
                            "outputPath": str(arguments.image_directory / food.filename),
                            "prompt": build_prompt(food),
                        },
                        ensure_ascii=False,
                    )
                )
            return 0
        if arguments.command == "review-plans":
            for food in missing:
                print(
                    json.dumps(
                        build_review_plan(
                            food,
                            arguments.image_directory,
                            arguments.reference_directory,
                            arguments.review_directory,
                        ),
                        ensure_ascii=False,
                    )
                )
            return 0
        if arguments.command == "validate-review":
            if not arguments.english_name:
                raise ValueError("validate-review에는 --english-name이 필요합니다.")
            matching = [
                food for food in foods if food.english_name == arguments.english_name
            ]
            if not matching:
                raise ValueError(f"알 수 없는 englishName: {arguments.english_name}")
            errors = validate_review(
                matching[0], arguments.review_directory, arguments.image_directory
            )
            for error in errors:
                print(error, file=sys.stderr)
            if not errors:
                print(f"{arguments.english_name} 이미지 검토 계약 검증 완료")
            return 1 if errors else 0
        errors = validate_images(foods, arguments.image_directory)
        for error in errors:
            print(error, file=sys.stderr)
        if not errors:
            print(f"음식 이미지 {len(foods)}개 검증 완료")
        return 1 if errors else 0
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(error, file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
