#!/usr/bin/env python3
"""점검 목록의 개발 음식 이미지를 조건부 업로드하고 체크섬을 검증."""

from __future__ import annotations

import argparse
import base64
import hashlib
import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import urlopen


PREFIX = "assets/images/foods/"
CACHE_CONTROL = "public, max-age=300, s-maxage=86400"
REGION = "ap-northeast-2"
KEY_PATTERN = re.compile(r"assets/images/foods/(?:[a-z0-9]+(?:-[a-z0-9]+)*\.png|webp-v1/[a-z0-9]+(?:-[a-z0-9]+)*\.webp)")
BUCKET_PATTERN = re.compile(r"recommend-food-food-images-dev-[a-z0-9]{3,12}-([0-9]{12})")


class UploadError(ValueError):
    """인증정보와 AWS 원문 응답을 포함하지 않는 작업 오류."""


class AwsError(UploadError):
    def __init__(self, operation: str, code: str):
        super().__init__(f"AWS {operation} 실패 ({code})")
        self.code = code


class AwsCli:
    """CloudShell의 현재 임시 자격 증명으로 AWS CLI 호출."""

    def call(self, service: str, operation: str, *arguments: str) -> dict:
        result = subprocess.run(
            ["aws", service, operation, *arguments, "--region", REGION,
             "--output", "json", "--no-cli-pager"],
            capture_output=True, text=True, timeout=120, check=False,
        )
        if result.returncode:
            match = re.search(r"An error occurred \(([A-Za-z0-9]+)\)", result.stderr)
            raise AwsError(operation, match[1] if match else "CLI_ERROR")
        try:
            return json.loads(result.stdout)
        except json.JSONDecodeError as error:
            raise UploadError(f"AWS {operation} 응답 형식 오류") from error


def digest(path: Path) -> str:
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def load_manifest(path: Path, source_root: Path) -> list[dict]:
    """AWS 호출 전에 전체 목록의 경로·중복·승인 값·원본 해시 확인."""

    entries = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(entries, list) or not entries:
        raise UploadError("이전 목록은 비어 있지 않은 배열이어야 합니다.")
    root = source_root.resolve(strict=True)
    seen: set[str] = set()
    for entry in entries:
        if not isinstance(entry, dict):
            raise UploadError("이전 목록 항목 형식 오류")
        key = entry.get("objectKey")
        if not isinstance(key, str) or not KEY_PATTERN.fullmatch(key):
            raise UploadError("이미지 객체 키 형식 오류")
        if key in seen:
            raise UploadError(f"중복 객체 키: {key}")
        seen.add(key)
        if (entry.get("sourcePath") != key
                or entry.get("dbImagePath") != "/" + key
                or entry.get("contentType") != ("image/webp" if key.endswith(".webp") else "image/png")
                or entry.get("inSeed") is not True
                or (entry.get("width"), entry.get("height")) != (941, 1672)
                or type(entry.get("bytes")) is not int or entry["bytes"] <= 0
                or not isinstance(entry.get("sha256"), str)
                or not re.fullmatch(r"[0-9a-f]{64}", entry["sha256"])):
            raise UploadError(f"이전 목록 계약 불일치: {key}")
        source = root / key
        if (source.is_symlink() or not source.resolve(strict=True).is_relative_to(root)
                or any(parent.is_symlink() for parent in source.parents if parent != root and parent.is_relative_to(root))):
            raise UploadError(f"심볼릭 링크 원본 사용 불가: {key}")
        if not source.is_file() or source.stat().st_size != entry["bytes"] or digest(source) != entry["sha256"]:
            raise UploadError(f"원본 이미지와 점검 해시 불일치: {key}")
    return entries


def checksum(entry: dict) -> str:
    return base64.b64encode(bytes.fromhex(entry["sha256"])).decode("ascii")


def verify_object(aws: AwsCli, bucket: str, owner: str, entry: dict) -> None:
    """기존 객체·신규 객체의 전체 SHA-256 및 제공 메타데이터 검증."""

    head = aws.call("s3api", "head-object", "--bucket", bucket,
                    "--expected-bucket-owner", owner, "--key", entry["objectKey"],
                    "--checksum-mode", "ENABLED")
    if (head.get("ContentLength") != entry["bytes"]
            or head.get("ChecksumSHA256") != checksum(entry)
            or head.get("ContentType") != entry["contentType"]
            or head.get("CacheControl") != CACHE_CONTROL
            or head.get("ServerSideEncryption") != "AES256"):
        raise UploadError(f"S3 객체 내용·메타데이터 불일치: {entry['objectKey']}")


def validate_base_url(value: str) -> str:
    uri = urlsplit(value)
    if (uri.scheme != "https" or not uri.hostname
            or not re.fullmatch(r"[a-z0-9]+\.cloudfront\.net", uri.netloc)
            or uri.path not in ("", "/") or uri.query or uri.fragment):
        raise UploadError("개발 CloudFront의 HTTPS origin이 필요합니다.")
    return value.rstrip("/")


def verify_delivery(base_url: str, entry: dict) -> None:
    """서명 없는 CloudFront GET의 HTTP 200과 실제 다운로드 해시 확인."""

    try:
        with urlopen(base_url + "/" + entry["objectKey"], timeout=30) as response:
            if response.status != 200:
                raise UploadError("CloudFront HTTP 200 확인 실패")
            value = hashlib.sha256()
            size = 0
            while chunk := response.read(65536):
                size += len(chunk)
                if size > entry["bytes"]:
                    raise UploadError("CloudFront 이미지 크기 초과")
                value.update(chunk)
    except URLError as error:
        raise UploadError(f"CloudFront 조회 실패: {entry['objectKey']}") from error
    if size != entry["bytes"] or value.hexdigest() != entry["sha256"]:
        raise UploadError(f"CloudFront 이미지 해시 불일치: {entry['objectKey']}")


def validate_target(bucket: str, base_url: str, aws: AwsCli) -> tuple[str, str]:
    """개발 전용 대상과 현재 IAM 주체 검증 후 소유 계정·origin 반환."""
    match = BUCKET_PATTERN.fullmatch(bucket)
    if not match:
        raise UploadError("개발 이미지 버킷 이름만 허용합니다.")
    base_url = validate_base_url(base_url)
    identity = aws.call("sts", "get-caller-identity")
    owner = identity.get("Account")
    if owner != match[1] or not identity.get("Arn") or identity["Arn"].endswith(":root"):
        raise UploadError("동일 계정의 IAM 사용자·역할로 실행해야 합니다. root 사용 불가")
    return owner, base_url


def require_webp(entries: list[dict]) -> None:
    """원본 PNG를 원격으로 보내기 전에 WebP 게시 대상만 허용."""
    if not entries or any(entry.get("contentType") != "image/webp"
                          or not re.fullmatch(r"assets/images/foods/webp-v1/[a-z0-9]+(?:-[a-z0-9]+)*\.webp", entry.get("objectKey", ""))
                          for entry in entries):
        raise UploadError("S3 게시에는 WebP 파생본만 허용합니다. PNG는 로컬 원본으로 보존하세요.")


def upload(entries: list[dict], source_root: Path, bucket: str, base_url: str, aws: AwsCli) -> dict:
    """개발 버킷에 신규 키만 업로드. 동일 객체는 검증 후 재사용, 다른 객체는 중단."""

    require_webp(entries)
    owner, base_url = validate_target(bucket, base_url, aws)
    # 객체 확인 전 전체 목록 조회. 업로드 역할의 prefix 제한과 일치하는 요청
    listing = aws.call("s3api", "list-objects-v2", "--bucket", bucket,
                       "--expected-bucket-owner", owner, "--prefix", PREFIX)
    existing = {item["Key"] for item in listing.get("Contents", [])}
    for entry in entries:
        if entry["objectKey"] in existing:
            verify_object(aws, bucket, owner, entry)
    uploaded = skipped = 0
    with tempfile.TemporaryDirectory(prefix="food-images-upload-") as directory:
        # 검증과 업로드 사이 원본 변경으로 인한 다른 이미지 업로드 방지
        for entry in entries:
            snapshot = Path(directory) / entry["objectKey"]
            snapshot.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source_root / entry["sourcePath"], snapshot)
            if digest(snapshot) != entry["sha256"]:
                raise UploadError(f"업로드 준비 중 원본 변경: {entry['objectKey']}")
        for entry in entries:
            key = entry["objectKey"]
            if key in existing:
                skipped += 1
                continue
            try:
                aws.call("s3api", "put-object", "--bucket", bucket,
                         "--expected-bucket-owner", owner, "--key", key,
                         "--body", str(Path(directory) / key),
                         "--if-none-match", "*", "--content-type", entry["contentType"],
                         "--cache-control", CACHE_CONTROL,
                         "--server-side-encryption", "AES256",
                         "--checksum-algorithm", "SHA256", "--checksum-sha256", checksum(entry))
                uploaded += 1
            except AwsError as error:
                if error.code not in ("PreconditionFailed", "412"):
                    raise
                # 사전 조회 이후 다른 실행이 같은 키를 생성한 경우 동일 내용만 재사용
                skipped += 1
            verify_object(aws, bucket, owner, entry)
            print(f"S3 검증 완료: {key}", flush=True)
    for entry in entries:
        verify_delivery(base_url, entry)
        print(f"CloudFront 검증 완료: {entry['objectKey']}", flush=True)
    return {"uploaded": uploaded, "reused": skipped, "verified": len(entries),
            "bytes": sum(entry["bytes"] for entry in entries),
            "unlistedRemoteKeys": len(existing - {entry["objectKey"] for entry in entries})}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--source-root", type=Path, default=Path.cwd())
    parser.add_argument("--bucket")
    parser.add_argument("--base-url")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        entries = load_manifest(args.manifest, args.source_root)
        if args.apply:
            if not args.bucket or not args.base_url:
                raise UploadError("--apply에는 --bucket과 --base-url이 필요합니다.")
            result = upload(entries, args.source_root, args.bucket, args.base_url, AwsCli())
        else:
            result = {"mode": "dry-run", "objects": len(entries), "bytes": sum(e["bytes"] for e in entries)}
        print(json.dumps(result, ensure_ascii=False))
        return 0
    except UploadError as error:
        print(f"업로드 중단: {error}", file=sys.stderr)
        return 1
    except (OSError, json.JSONDecodeError, subprocess.SubprocessError):
        # AWS stderr, 계정·버킷 식별자와 로컬 시스템 오류의 원문 노출 방지
        print("업로드 중단: 원본·설정·권한·기존 객체 또는 조회 결과를 확인하세요. 기존 객체는 덮어쓰지 않습니다.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
