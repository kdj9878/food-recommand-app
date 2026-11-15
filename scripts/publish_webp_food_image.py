#!/usr/bin/env python3
"""승인된 로컬 PNG와 연결된 WebP만 게시하고 교체 시 이전 WebP 버전 보존."""

import argparse
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

import food_image_publication as publication
import upload_food_images as upload


def prepare(root: Path, english_name: str, request_id: str | None,
            manifest: Path, previous_manifest: Path | None = None) -> dict:
    """원본의 시각 승인과 파생본 해시를 연결하고 교체 기대 해시는 이전 WebP로 변환."""
    plan = publication.prepare(root, english_name, request_id)
    key = "assets/images/foods/webp-v1/" + english_name + ".webp"
    entries = upload.load_manifest(manifest, manifest.parent)
    entry = next((item for item in entries if item["objectKey"] == key), None)
    if entry is None or entry.get("sourcePngSha256") != plan["entry"]["sha256"]:
        raise ValueError("승인된 PNG와 WebP 파생본의 원본 해시가 다릅니다.")
    if plan["mode"] == "replace":
        if previous_manifest is None:
            raise ValueError("교체에는 이전 WebP manifest가 필요합니다.")
        previous = next((item for item in upload.load_manifest(previous_manifest, previous_manifest.parent)
                         if item["objectKey"] == key), None)
        if previous is None or previous.get("sourcePngSha256") != plan["expectedPreviousSha256"]:
            raise ValueError("승인된 교체 전 PNG와 이전 WebP의 원본 해시가 다릅니다.")
        plan["expectedPreviousSha256"] = previous["sha256"]
    plan["entry"] = entry
    return plan


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=publication.assets.ROOT)
    parser.add_argument("--english-name", required=True)
    parser.add_argument("--request-id")
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--previous-manifest", type=Path)
    parser.add_argument("--bucket")
    parser.add_argument("--base-url")
    parser.add_argument("--distribution-id")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        root = args.root.resolve(strict=True)
        plan = prepare(root, args.english_name, args.request_id, args.manifest, args.previous_manifest)
        if not args.apply:
            print(json.dumps(plan, ensure_ascii=False))
            return 0
        if not args.bucket or not args.base_url or (plan["mode"] == "replace" and not args.distribution_id):
            raise ValueError("게시 대상·교체 배포 설정이 필요합니다.")
        with tempfile.TemporaryDirectory(prefix="approved-food-webp-") as directory:
            snapshot_root = Path(directory)
            entry = plan["entry"]
            snapshot = snapshot_root / entry["sourcePath"]
            snapshot.parent.mkdir(parents=True)
            shutil.copyfile(args.manifest.parent / entry["sourcePath"], snapshot)
            if upload.digest(snapshot) != entry["sha256"]:
                raise ValueError("게시 준비 중 WebP 파일이 변경됐습니다.")
            aws = upload.AwsCli()
            if plan["mode"] == "create":
                result = upload.upload([entry], snapshot_root, args.bucket, args.base_url, aws)
            else:
                journal = root / "artifacts/food-image-publication" / (args.english_name + "-" + args.request_id + "-webp.jsonl")
                if any(path.is_symlink() for path in (journal, *journal.parents)):
                    raise ValueError("게시 이력 경로의 심볼릭 링크는 허용하지 않습니다.")
                result = publication.replace(plan, snapshot, args.bucket, args.base_url,
                                             args.distribution_id, journal, aws)
            print(json.dumps(result, ensure_ascii=False))
        return 0
    except (ValueError, OSError, KeyError, TypeError, subprocess.SubprocessError):
        print("WebP 게시 실패: 원본 승인·현재 및 이전 파생본·대상·복구 이력을 확인하세요.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
