#!/usr/bin/env python3
"""main 배포의 시드 PNG를 WebP로 게시하고 EC2 기동 전 CDN 전달까지 검증."""

import argparse
import base64
import binascii
import json
from pathlib import Path
import re
import subprocess
import sys

import food_image_assets as assets
import food_image_publication as publication
import optimize_food_images as optimizer
import upload_food_images as upload


class ConfigurationError(ValueError):
    """설정 값 없이 누락된 변수 이름만 노출하는 배포 설정 오류."""


def validate_configuration(bucket: str, origin: str, distribution: str) -> None:
    """원격 요청 전에 필수 설정의 누락·형식 검사. 실제 값은 오류에 포함하지 않음."""
    values = {"FOOD_IMAGES_S3_BUCKET": bucket, "FOOD_IMAGES_BASE_URL": origin,
              "FOOD_IMAGES_DISTRIBUTION_ID": distribution}
    missing = [name for name, value in values.items() if not value.strip()]
    if missing:
        raise ConfigurationError("production 필수 변수 누락: " + ", ".join(missing))
    if not upload.BUCKET_PATTERN.fullmatch(bucket):
        raise ConfigurationError("FOOD_IMAGES_S3_BUCKET 형식 오류")
    try:
        upload.validate_base_url(origin)
    except upload.UploadError as error:
        raise ConfigurationError("FOOD_IMAGES_BASE_URL 형식 오류") from error
    if not re.fullmatch(r"[A-Z0-9]+", distribution):
        raise ConfigurationError("FOOD_IMAGES_DISTRIBUTION_ID 형식 오류")


def git(root: Path, *arguments: str) -> str:
    """배포 커밋의 파일과 이력을 셸 해석 없이 조회. 오류 시 배포 중단."""
    return subprocess.run(["git", *arguments], cwd=root, text=True, check=True,
                          capture_output=True).stdout


def select_foods(root: Path, since: str | None = None) -> list[assets.Food]:
    """성공한 배포 이후 변경 PNG·신규 시드만 선택. 최초·인코더 변경은 전체 선택."""
    foods = assets.load_foods(root / "seed/cuisines")
    if not since:
        return foods
    if not re.fullmatch(r"[0-9a-f]{40}|[0-9a-f]{64}", since):
        raise ValueError("비교 기준에는 성공한 배포의 전체 커밋 SHA가 필요합니다.")
    git(root, "rev-parse", "--verify", since + "^{commit}")
    git(root, "merge-base", "--is-ancestor", since, "HEAD")
    # 자동 게시 도입 전의 성공 이력은 S3 동기화 기준으로 사용하지 않음
    previous_files = set(git(root, "ls-tree", "-r", "--name-only", "-z", since).split("\0"))
    if "scripts/deploy_food_images.py" not in previous_files:
        return foods
    changed = set(git(root, "diff", "--name-only", "-z", since, "HEAD", "--").split("\0"))
    if changed & {"scripts/optimize_food_images.py", "scripts/requirements-images.txt"}:
        return foods
    previous_names = set()
    for path in previous_files:
        if path.startswith("seed/cuisines/") and path.endswith(".json"):
            document = json.loads(git(root, "show", since + ":" + path))
            previous_names.update(food["englishName"] for food in document["foods"])
    return [food for food in foods if upload.PREFIX + food.filename in changed
            or food.english_name not in previous_names]


def build(root: Path, output: Path, since: str | None = None) -> list[dict]:
    """선택한 원본만 검증·변환. 변경이 없으면 빈 manifest만 생성하고 변환 생략."""
    entries = []
    for food in select_foods(root, since):
        key = upload.PREFIX + food.filename
        source = publication.safe_file(root / key, root)
        publication.validate_png(source)
        entries.append({"sourcePath": key, "objectKey": key, "dbImagePath": "/" + key,
                        "bytes": source.stat().st_size, "sha256": upload.digest(source),
                        "width": 941, "height": 1672, "contentType": "image/png", "inSeed": True})
    # main 병합이 배포 승인 기준. 로컬 artifacts의 평가 파일은 CI에 전달하지 않음
    output.mkdir(parents=True, exist_ok=False)
    manifest = output / "png-manifest.json"
    manifest.write_text(json.dumps(entries))
    if not entries:
        return []
    optimizer.optimize(manifest, root, output / "webp")
    return upload.load_manifest(output / "webp/webp-manifest.json", output / "webp")


def publish(entries: list[dict], source: Path, bucket: str, origin: str,
            distribution: str, release: str, output: Path, aws: upload.AwsCli) -> dict:
    """신규 조건부 게시·동일 객체 재사용·버전 보존 교체. 원격 삭제는 수행하지 않음."""
    upload.require_webp(entries)
    owner, origin = upload.validate_target(bucket, origin, aws)
    if not re.fullmatch(r"[A-Z0-9]+", distribution):
        raise ValueError("CloudFront 배포 ID가 필요합니다.")
    remote = aws.call("cloudfront", "get-distribution", "--id", distribution)["Distribution"]
    origins = remote["DistributionConfig"]["Origins"]["Items"]
    if ("https://" + remote["DomainName"] != origin or len(origins) != 1
            or origins[0]["DomainName"] != bucket + ".s3." + upload.REGION + ".amazonaws.com"):
        raise ValueError("CloudFront와 S3 대상이 일치하지 않습니다.")
    results = {"created": 0, "replaced": 0, "reused": 0}
    for entry in entries:
        try:
            previous = aws.call("s3api", "head-object", "--bucket", bucket,
                                "--expected-bucket-owner", owner, "--key", entry["objectKey"],
                                "--checksum-mode", "ENABLED")
        except upload.AwsError as error:
            if error.code not in ("404", "NoSuchKey", "NotFound"):
                raise
            upload.upload([entry], source, bucket, origin, aws)
            results["created"] += 1
            continue
        if previous.get("ChecksumSHA256") == upload.checksum(entry):
            upload.verify_object(aws, bucket, owner, entry)
            try:
                upload.verify_delivery(origin, entry)
            except upload.UploadError:
                # S3 쓰기 후 중단된 재실행의 오래된 CDN 캐시 복구
                publication.invalidate_and_verify(entry, origin, distribution, release + ":" + entry["sha256"], aws)
            results["reused"] += 1
        else:
            checksum = base64.b64decode(previous.get("ChecksumSHA256", ""), validate=True)
            if len(checksum) != 32:
                raise ValueError("기존 S3 이미지의 SHA-256이 필요합니다.")
            plan = {"entry": entry, "expectedPreviousSha256": checksum.hex(), "requestId": release}
            publication.replace(plan, source / entry["sourcePath"], bucket, origin, distribution,
                                output / (Path(entry["objectKey"]).stem + ".jsonl"), aws)
            results["replaced"] += 1
    return results


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=assets.ROOT)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--bucket", required=True)
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--distribution-id", required=True)
    parser.add_argument("--release", required=True)
    parser.add_argument("--since", help="마지막 성공한 서버 배포의 전체 커밋 SHA. 없으면 최초 전체 게시")
    parser.add_argument("--full", action="store_true", help="전체 이미지 복구·검증을 명시적으로 실행")
    args = parser.parse_args(argv)
    stage = "원본 선택·WebP 변환"
    try:
        entries = build(args.root.resolve(strict=True), args.output, None if args.full else args.since)
        if not entries:
            print(json.dumps({"created": 0, "replaced": 0, "reused": 0, "skipped": True}))
            return 0
        stage = "배포 설정 검증"
        validate_configuration(args.bucket, args.base_url, args.distribution_id)
        stage = "S3·CloudFront 게시·검증"
        result = publish(entries, args.output / "webp", args.bucket, args.base_url,
                         args.distribution_id, args.release, args.output, upload.AwsCli())
        print(json.dumps(result))
        return 0
    except ConfigurationError as error:
        print("음식 이미지 게시 실패: " + str(error), file=sys.stderr)
        return 1
    except upload.AwsError as error:
        print("음식 이미지 게시 실패: " + str(error), file=sys.stderr)
        return 1
    except (ValueError, OSError, KeyError, TypeError, binascii.Error, subprocess.SubprocessError) as error:
        print(f"음식 이미지 게시 실패: 단계={stage}, 오류={type(error).__name__}. 대상·권한·원본·S3 버전·게시 이력을 확인하세요.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
