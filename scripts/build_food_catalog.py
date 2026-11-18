"""음식 시드에서 요리 유형별 Markdown 카탈로그 생성."""

import argparse
import html
import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "seed/FOOD_CATALOG.md"
CUISINES = {
    "KR": "한식", "JP": "일식", "CN": "중식",
    "WEST": "양식", "SEA": "동남아", "MX": "멕시칸",
}


def cell(value: str) -> str:
    """음식 이름의 HTML·표 구분자·줄바꿈을 일반 텍스트로 표시."""
    return html.escape(value).replace("|", "&#124;").replace("\n", " ").replace("\r", " ")


def render_catalog(root: Path) -> str:
    """원본 순서를 유지한 목록과 로컬 PNG·레시피 존재 여부 생성."""
    sources = sorted((root / "seed/cuisines").glob("*.json"))
    if not sources:
        raise ValueError("음식 시드 JSON 파일이 없습니다.")
    groups = [json.loads(source.read_text(encoding="utf-8")) for source in sources]
    groups.sort(key=lambda group: list(CUISINES).index(group["cuisineType"])
                if group["cuisineType"] in CUISINES else len(CUISINES))
    total = sum(len(group["foods"]) for group in groups)
    lines = [
        "# 음식 카탈로그", "",
        f"요리 유형 **{len(groups)}개**, 음식 **{total}개**", "",
        "`seed/cuisines/*.json`에서 자동 생성한 문서입니다. 직접 수정하지 마세요.",
        "음식 추가·수정 또는 이미지 변경 후 저장소 루트에서 다음 명령으로 갱신합니다.", "",
        "```bash", "python3 scripts/build_food_catalog.py", "```", "",
        "이미지는 로컬 `assets/images/foods/{englishName}.png` 파일의 존재 여부이며, "
        "승인·원격 게시 상태를 의미하지 않습니다. 레시피는 비어 있지 않은 `aiRecipe`의 존재 여부입니다.", "",
        "## 전체 목록", "",
        "| 요리 유형 | 음식 수 | 전체 음식 |", "| --- | ---: | --- |",
    ]
    for group in groups:
        code = group["cuisineType"]
        label = cell(CUISINES.get(code, code))
        names = ", ".join(cell(food["name"]) for food in group["foods"])
        lines.append(f"| {label} ({cell(code)}) | {len(group['foods'])} | {names} |")
    for group in groups:
        code = group["cuisineType"]
        label = cell(CUISINES.get(code, code))
        lines.extend([
            "", f"## {label} ({cell(code)}) · {len(group['foods'])}개", "",
            f"원본: [JSON](cuisines/{code.lower()}.json) · 원본 배열 순서", "",
            "| 음식 | 카테고리 | 이미지 | AI 레시피 |",
            "| --- | --- | --- | --- |",
        ])
        for food in group["foods"]:
            image = root / "assets/images/foods" / f"{food['englishName']}.png"
            image_status = "있음" if image.is_file() else "없음"
            recipe_status = "있음" if food.get("aiRecipe") else "없음"
            lines.append(f"| {cell(food['name'])} | {cell(food['category'])} "
                         f"| {image_status} | {recipe_status} |")
    return "\n".join(lines) + "\n"


def main() -> int:
    """카탈로그 갱신 또는 --check로 생성 결과의 최신성 검사."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="파일 수정 없이 최신성 검사")
    args = parser.parse_args()
    content = render_catalog(ROOT)
    if args.check:
        if not OUTPUT.is_file() or OUTPUT.read_text(encoding="utf-8") != content:
            print("카탈로그 갱신 필요: python3 scripts/build_food_catalog.py")
            return 1
        print("음식 카탈로그가 최신입니다.")
        return 0
    OUTPUT.write_text(content, encoding="utf-8")
    print("seed/FOOD_CATALOG.md 생성 완료")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
