#!/usr/bin/env python3
"""검증된 PNG 원본을 보존하고 같은 해상도의 WebP 파생본·업로드 목록 생성."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys

from PIL import Image, features

import upload_food_images as upload


QUALITY = 82
METHOD = 6
VARIANT_PREFIX = "assets/images/foods/webp-v1/"


def optimize(manifest: Path, source_root: Path, output_root: Path) -> dict:
    """원본 전체 해시를 확인한 뒤 새 디렉터리에만 생성. 기존 출력은 덮어쓰지 않음."""
    entries = upload.load_manifest(manifest, source_root)
    if any(not item["objectKey"].endswith(".png") for item in entries):
        raise ValueError("PNG 원본 목록만 입력할 수 있습니다.")
    if not features.check("webp"):
        raise ValueError("WebP 인코더가 포함된 Pillow가 필요합니다.")
    # 기존 산출물·설정·원본을 새 실행이 덮어쓰지 않도록 독립 디렉터리 확보
    output_root.mkdir(parents=True, exist_ok=False)
    variants = []
    for entry in entries:
        source = source_root / entry["sourcePath"]
        key = VARIANT_PREFIX + Path(entry["objectKey"]).stem + ".webp"
        target = output_root / key
        target.parent.mkdir(parents=True, exist_ok=True)
        with Image.open(source) as image:
            if image.format != "PNG" or image.size != (941, 1672) or image.is_animated:
                raise ValueError("정적 941×1672 PNG 원본만 허용합니다.")
            image.load()
            converted = image.convert("RGBA" if "A" in image.getbands() else "RGB")
            with target.open("xb") as destination:
                converted.save(destination, format="WEBP", quality=QUALITY, method=METHOD)
        with Image.open(target) as result:
            result.load()
            if result.format != "WEBP" or result.size != (941, 1672):
                raise ValueError("WebP 디코딩·해상도 검증 실패")
        size = target.stat().st_size
        if size >= entry["bytes"]:
            raise ValueError("원본보다 작은 파생본만 게시할 수 있습니다.")
        if upload.digest(source) != entry["sha256"]:
            raise ValueError("변환 중 원본이 변경됐습니다.")
        variants.append({"sourcePath": key, "objectKey": key, "dbImagePath": "/" + key,
                         "bytes": size, "sha256": upload.digest(target), "width": 941, "height": 1672,
                         "contentType": "image/webp", "inSeed": True,
                         "sourcePngSha256": entry["sha256"]})
    manifest_path = output_root / "webp-manifest.json"
    with manifest_path.open("x", encoding="utf-8") as destination:
        json.dump(variants, destination, ensure_ascii=False, indent=2)
    upload.load_manifest(manifest_path, output_root)
    original_bytes = sum(item["bytes"] for item in entries)
    optimized_bytes = sum(item["bytes"] for item in variants)
    summary = {"images": len(variants), "originalBytes": original_bytes,
               "optimizedBytes": optimized_bytes,
               "reductionPercent": round(100 * (1 - optimized_bytes / original_bytes), 2),
               "quality": QUALITY, "method": METHOD, "width": 941, "height": 1672,
               "pillowVersion": Image.__version__, "webpVersion": features.version("webp")}
    with (output_root / "summary.json").open("x", encoding="utf-8") as destination:
        json.dump(summary, destination, ensure_ascii=False, indent=2)
    return summary


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--source-root", type=Path, default=Path.cwd())
    parser.add_argument("--output-root", type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        print(json.dumps(optimize(args.manifest, args.source_root, args.output_root), ensure_ascii=False))
        return 0
    except (ValueError, OSError) as error:
        print(f"변환 중단: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
