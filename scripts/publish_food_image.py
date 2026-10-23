#!/usr/bin/env python3
"""승인된 음식 이미지 한 개의 개발 S3 게시 계획과 명시적 실행."""

from __future__ import annotations

import argparse
import base64
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import time
import zlib
from pathlib import Path

import food_image_assets as assets
import upload_food_images as upload


def safe_file(path: Path, root: Path) -> Path:
    """프로젝트 내부의 일반 파일만 허용하고 심볼릭 링크 경로 거부."""
    if (not path.resolve(strict=True).is_relative_to(root.resolve(strict=True))
            or path.is_symlink() or any(p.is_symlink() for p in path.parents)):
        raise ValueError("승인 산출물은 프로젝트 내부의 심볼릭 링크가 아닌 파일이어야 합니다.")
    if not path.is_file():
        raise ValueError("승인 산출물 파일이 필요합니다.")
    return path


def validate_png(path: Path) -> None:
    """파일 전체의 PNG 청크 CRC와 종료 표식을 확인."""
    data = path.read_bytes()
    if data[:8] != assets.PNG_SIGNATURE:
        raise ValueError("유효한 PNG가 아닙니다.")
    position = 8
    kinds = []
    while position + 12 <= len(data):
        length = struct.unpack_from(">I", data, position)[0]
        kind = data[position + 4:position + 8]
        end = position + 8 + length
        if end + 4 > len(data) or zlib.crc32(data[position + 4:end]) != struct.unpack_from(">I", data, end)[0]:
            raise ValueError("PNG 청크 CRC 또는 길이 오류")
        kinds.append(kind)
        position = end + 4
        if kind == b"IEND":
            break
    if (not kinds or kinds[0] != b"IHDR" or b"IDAT" not in kinds
            or kinds[-1] != b"IEND" or position != len(data)):
        raise ValueError("완전한 PNG 파일이 필요합니다.")
    if assets.read_png_metadata(path) not in ((941, 1672, 2), (941, 1672, 6)):
        raise ValueError("최종 PNG 규격은 941x1672 RGB/RGBA여야 합니다.")


def prepare(root: Path, english_name: str, request_id: str | None) -> dict:
    """승인 평가를 재검증하고 DB·객체 키 계약을 만족하는 단일 게시 계획 생성."""
    food = assets.find_food(assets.load_foods(root / "seed/cuisines"), english_name)
    image_directory = root / "assets/images/foods"
    final = safe_file(image_directory / food.filename, root)
    review_root = root / "artifacts/food-image-review"
    expected = None
    if request_id is None:
        directory = review_root / english_name
        safe_file(directory / "visual-spec.json", root)
        safe_file(directory / "evaluation.json", root)
        evaluation = json.loads((directory / "evaluation.json").read_text())
    else:
        if not re.fullmatch(r"[a-zA-Z0-9-]+", request_id):
            raise ValueError("잘못된 재생성 요청 ID")
        document = assets.load_regeneration_requests(safe_file(root / "seed/food-image-regeneration-requests.json", root))
        if not all(isinstance(item, dict) for item in document["requests"]):
            raise ValueError("재생성 요청 항목은 객체여야 합니다.")
        matches = [r for r in document["requests"] if r.get("requestId") == request_id and r.get("englishName") == english_name]
        if len(matches) != 1:
            raise ValueError("음식에 대응하는 단일 재생성 요청이 필요합니다.")
        request = matches[0]
        if request.get("status") != "COMPLETED" or not request.get("approvedAt"):
            raise ValueError("사람 승인 후 로컬 적용이 완료된 재생성 요청만 게시할 수 있습니다.")
        expected = request.get("currentImageSha256")
        if not isinstance(expected, str) or not re.fullmatch(r"[0-9a-f]{64}", expected):
            raise ValueError("교체 전 이미지 해시가 필요합니다.")
        directory = assets.regeneration_review_directory(request, review_root)
        safe_file(directory / "visual-spec.json", root)
        safe_file(directory / "evaluation.json", root)
        evaluation = json.loads((directory / "evaluation.json").read_text())
        if not isinstance(evaluation, dict):
            raise ValueError("평가 JSON은 객체여야 합니다.")
        if (request.get("selectedSha256") != evaluation.get("selectedSha256")
                or request.get("selected") != evaluation.get("selected")
                or request.get("finalImageSha256") != assets.file_digest(final)):
            raise ValueError("재생성 승인·적용 이력과 평가 해시 불일치")
    if not isinstance(evaluation, dict) or not isinstance(evaluation.get("candidates"), list):
        raise ValueError("평가 JSON에는 후보 배열이 필요합니다.")
    selected = evaluation.get("selected")
    if (not isinstance(selected, str)
            or not re.fullmatch(r"candidate-[a-z0-9-]+\.png", selected)):
        raise ValueError("선택 후보 파일명이 올바르지 않습니다.")
    candidate = safe_file(directory / selected, root)
    for item in evaluation.get("candidates", []):
        if not isinstance(item, dict):
            raise ValueError("후보 평가는 객체여야 합니다.")
        name = item.get("file")
        if name != "current":
            if not isinstance(name, str) or not re.fullmatch(r"candidate-[a-z0-9-]+\.png", name):
                raise ValueError("평가 후보 파일명이 올바르지 않습니다.")
            safe_file(directory / name, root)
    if request_id is not None:
        assets.validate_regeneration_evaluation(request, review_root)
    errors = assets.validate_review(food, directory.parent, image_directory) if request_id is None else []
    if errors:
        raise ValueError("; ".join(errors))
    value = assets.file_digest(final)
    if value != evaluation.get("selectedSha256") or assets.file_digest(candidate) != value:
        raise ValueError("최종 이미지·선택 후보·승인 해시 불일치")
    validate_png(final)
    key = upload.PREFIX + food.filename
    return {"mode": "replace" if request_id else "create", "englishName": english_name,
            "requestId": request_id, "expectedPreviousSha256": expected,
            "entry": {"objectKey": key, "sourcePath": key, "dbImagePath": "/" + key,
                      "bytes": final.stat().st_size, "sha256": value,
                      "width": 941, "height": 1672, "inSeed": True, "contentType": "image/png"}}


def record(path: Path, event: dict) -> None:
    """복구 이력을 덮어쓰지 않고 추가하며 원격 변경 전에 디스크 반영."""
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8") as file:
        file.write(json.dumps(event, ensure_ascii=False) + "\n")
        file.flush()
        os.fsync(file.fileno())


def replace(plan: dict, snapshot: Path, bucket: str, base_url: str, distribution: str,
            journal: Path, aws: upload.AwsCli) -> dict:
    """승인된 이전 SHA-256·ETag에 한해 버전 보존 교체 후 CDN 무효화·전체 해시 검증."""
    owner, origin = upload.validate_target(bucket, base_url, aws)
    entry = plan["entry"]
    if not re.fullmatch(r"[A-Z0-9]+", distribution):
        raise ValueError("CloudFront 배포 ID가 필요합니다.")
    remote = aws.call("cloudfront", "get-distribution", "--id", distribution)["Distribution"]
    origins = remote["DistributionConfig"]["Origins"]["Items"]
    if ("https://" + remote["DomainName"] != origin or len(origins) != 1 or not any(
            item["DomainName"] == bucket + ".s3." + upload.REGION + ".amazonaws.com" for item in origins)):
        raise ValueError("CloudFront 도메인·S3 원본이 대상과 일치하지 않습니다.")
    if aws.call("s3api", "get-bucket-versioning", "--bucket", bucket,
                "--expected-bucket-owner", owner).get("Status") != "Enabled":
        raise ValueError("교체에는 S3 버전 관리 활성화가 필요합니다.")
    previous = aws.call("s3api", "head-object", "--bucket", bucket,
                        "--expected-bucket-owner", owner, "--key", entry["objectKey"], "--checksum-mode", "ENABLED")
    publication = entry["sha256"] + ":" + plan["expectedPreviousSha256"]
    history = [json.loads(line) for line in journal.read_text().splitlines()] if journal.exists() else []
    if not all(isinstance(item, dict) for item in history):
        raise ValueError("게시 복구 이력 형식이 잘못되었습니다.")
    if previous.get("ChecksumSHA256") == upload.checksum(entry):
        if not any(item.get("event") == "prepared" and item.get("publication") == publication
                   and item.get("bucket") == bucket and item.get("key") == entry["objectKey"] for item in history):
            raise ValueError("이미 교체된 이미지의 복구 이력이 없어 중단합니다.")
    else:
        expected = base64.b64encode(bytes.fromhex(plan["expectedPreviousSha256"])).decode("ascii")
        if previous.get("ChecksumSHA256") != expected:
            raise ValueError("원격 이미지가 승인 당시 이전 해시와 달라 교체할 수 없습니다.")
        version = previous.get("VersionId")
        etag = previous.get("ETag")
        if not version or version == "null" or not etag:
            raise ValueError("이전 객체의 VersionId와 ETag가 필요합니다.")
        backup = aws.call("s3api", "head-object", "--bucket", bucket,
                          "--expected-bucket-owner", owner, "--key", entry["objectKey"],
                          "--version-id", version, "--checksum-mode", "ENABLED")
        if backup.get("ChecksumSHA256") != expected:
            raise ValueError("복구용 이전 객체 버전의 해시가 다릅니다.")
        record(journal, {"event": "prepared", "publication": publication, "bucket": bucket,
                         "key": entry["objectKey"], "previousVersionId": version, "previousETag": etag})
        result = aws.call("s3api", "put-object", "--bucket", bucket,
                          "--expected-bucket-owner", owner, "--key", entry["objectKey"],
                          "--body", str(snapshot), "--if-match", etag,
                          "--content-type", "image/png", "--cache-control", upload.CACHE_CONTROL,
                          "--server-side-encryption", "AES256", "--checksum-algorithm", "SHA256",
                          "--checksum-sha256", upload.checksum(entry))
        record(journal, {"event": "written", "publication": publication, "versionId": result.get("VersionId")})
    upload.verify_object(aws, bucket, owner, entry)
    # 호출 도중 실패한 경우에도 같은 내용과 경로는 동일 invalidation으로 재개
    batch = {"Paths": {"Quantity": 1, "Items": ["/" + entry["objectKey"]]},
             "CallerReference": hashlib.sha256((plan["requestId"] + ":" + publication).encode()).hexdigest()}
    invalidation = aws.call("cloudfront", "create-invalidation", "--distribution-id", distribution,
                            "--invalidation-batch", json.dumps(batch))["Invalidation"]
    for _ in range(30):
        status = aws.call("cloudfront", "get-invalidation", "--distribution-id", distribution,
                          "--id", invalidation["Id"])["Invalidation"]["Status"]
        if status == "Completed":
            break
        time.sleep(2)
    else:
        raise ValueError("CloudFront 무효화가 아직 완료되지 않았습니다. 같은 명령으로 재실행하세요.")
    upload.verify_delivery(origin, entry)
    record(journal, {"event": "verified", "publication": publication, "invalidationId": invalidation["Id"]})
    return {"mode": "replace", "verified": 1, "sha256": entry["sha256"]}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=assets.ROOT)
    parser.add_argument("--english-name", required=True)
    parser.add_argument("--request-id")
    parser.add_argument("--bucket")
    parser.add_argument("--base-url")
    parser.add_argument("--distribution-id")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        root = args.root.resolve(strict=True)
        plan = prepare(root, args.english_name, args.request_id)
        if not args.apply:
            print(json.dumps(plan, ensure_ascii=False))
            return 0
        if not args.bucket or not args.base_url:
            raise ValueError("--apply에는 개발 --bucket과 --base-url이 필요합니다.")
        if plan["mode"] == "replace" and not args.distribution_id:
            raise ValueError("교체에는 --distribution-id가 필요합니다.")
        with tempfile.TemporaryDirectory(prefix="approved-food-image-") as directory:
            snapshot_root = Path(directory)
            entry = plan["entry"]
            snapshot = snapshot_root / entry["sourcePath"]
            snapshot.parent.mkdir(parents=True)
            shutil.copyfile(root / entry["sourcePath"], snapshot)
            if upload.digest(snapshot) != entry["sha256"]:
                raise ValueError("게시 준비 중 원본 이미지가 변경되었습니다.")
            aws = upload.AwsCli()
            if plan["mode"] == "create":
                result = upload.upload([entry], snapshot_root, args.bucket, args.base_url, aws)
            else:
                journal_dir = root / "artifacts/food-image-publication"
                if any(p.is_symlink() for p in (journal_dir, *journal_dir.parents)):
                    raise ValueError("게시 이력 경로에 심볼릭 링크를 사용할 수 없습니다.")
                journal = journal_dir / (plan["englishName"] + "-" + args.request_id + ".jsonl")
                if journal.is_symlink():
                    raise ValueError("게시 이력 파일에 심볼릭 링크를 사용할 수 없습니다.")
                result = replace(plan, snapshot, args.bucket, args.base_url, args.distribution_id, journal, aws)
            print(json.dumps(result, ensure_ascii=False))
        return 0
    except (ValueError, OSError, KeyError, TypeError, subprocess.SubprocessError):
        # AWS 원문 응답·인증정보·실제 대상 식별자의 로그 유출 방지
        print("게시 실패: 승인 파일, 설정, 원격 상태와 로컬 복구 이력을 확인하세요. 기존 이력은 보존됩니다.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
