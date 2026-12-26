#!/usr/bin/env python3
"""서버 번역 등록 전 HTTPS 게시물과 로컬 확정 산출물의 일치 검증."""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "legal-site/public/legal"


def verify(base_url: str = "https://meochuri.xyz", output: Path = OUTPUT) -> int:
    """일본어 문서·지원·목록·manifest가 정확히 게시됐을 때 검증 파일 수 반환.

    HTTPS 동일 출처의 응답만 허용하며 불일치·HTTP 오류·시간 초과 시 예외 발생.
    서버 등록 전에 호출하며 개인정보나 인증 정보를 전송하지 않음.
    """
    origin = urlsplit(base_url)
    if origin.scheme != "https" or not origin.netloc or origin.username or origin.password or origin.path not in ("", "/") or origin.query or origin.fragment:
        raise ValueError("HTTPS 게시 출처만 지정할 수 있습니다.")
    manifest = json.loads((output / "manifest.json").read_text())
    documents = [item for item in manifest["documents"] if item.get("locale") == "ja"]
    if len(documents) != 6 or any(item.get("status") != "published" for item in documents):
        raise ValueError("확정 일본어 문서 6종이 필요합니다.")
    paths = {"manifest.json", "assets/legal.css", "ja/index.html", "ja/consents/index.html", "ja/support/index.html"}
    for item in documents:
        for key in ("url", "versionUrl"):
            url = urlsplit(item[key])
            if url.scheme != "https" or url.netloc != "meochuri.xyz" or not url.path.startswith("/legal/ja/") or ".." in url.path.split("/"):
                raise ValueError("일본어 게시 경로가 잘못되었습니다.")
            paths.add(url.path.removeprefix("/legal/") + "/index.html")
    for relative in sorted(paths):
        path = "/legal/" + relative.removesuffix("index.html")
        request = Request(base_url.rstrip("/") + path, headers={"Cache-Control": "no-cache"})
        with urlopen(request, timeout=15) as response:
            final = urlsplit(response.url)
            if (final.scheme, final.netloc) != (origin.scheme, origin.netloc):
                raise ValueError("다른 출처로 이동한 게시물입니다.")
            if response.status != 200 or response.read() != (output / relative).read_bytes():
                raise ValueError(f"게시 산출물 불일치: {path}")
    return len(paths)


def verify_api() -> int:
    """배포 후 공개 문서 API의 ko·ja 정책 동일성과 실제 일본어 게시 참조 검증.

    현재 앱 버전 헤더로 비인증 조회만 수행하며 회원·동의 결정을 생성하지 않음.
    """
    manifest = json.loads((OUTPUT / "manifest.json").read_text())
    expected = {item["type"].replace("PRIVACY_POLICY", "PRIVACY_PROCESSING"): item
                for item in manifest["documents"] if item.get("locale") == "ja"}
    registry = json.loads((ROOT / "legal-site/japanese-translations.json").read_text())
    titles = {item["source"]: item["title"] for item in registry["documents"]}
    version = re.search(r"^version:\s*([^+\s]+)", (ROOT / "pubspec.yaml").read_text(), re.MULTILINE).group(1)
    responses = {}
    for locale in ("ko", "ja"):
        request = Request("https://api.meochuri.xyz/api/privacy/consent-documents", headers={
            "Accept-Language": locale, "X-App-Platform": "android", "X-App-Version": version,
            "Cache-Control": "no-cache",
        })
        with urlopen(request, timeout=15) as response:
            if response.url != request.full_url or response.status != 200 or response.headers.get("Content-Language") != locale:
                raise ValueError("문서 API의 공개 상태·출처·응답 언어가 일치하지 않습니다.")
            documents = json.load(response)
        if not isinstance(documents, list) or len(documents) != 6:
            raise ValueError("문서 API에 현재 정책 6종이 필요합니다.")
        responses[locale] = {item["type"]: item for item in documents}
        if set(responses[locale]) != set(expected):
            raise ValueError("문서 API의 정책 유형이 게시본과 다릅니다.")
    for kind, document in expected.items():
        korean, japanese = responses["ko"][kind], responses["ja"][kind]
        if any(korean[key] != japanese[key] for key in ("id", "version", "required", "effectiveAt")):
            raise ValueError("언어 변경으로 정책 식별·계약이 달라졌습니다.")
        if (japanese["version"], japanese["contentUrl"], japanese["title"]) != (
                document["version"], document["versionUrl"], titles[document["source"]]):
            raise ValueError("문서 API의 일본어 버전·전문 URL·제목이 게시본과 다릅니다.")
    return len(expected)


def main() -> int:
    """게시 검증 CLI 실행. 실패 시 비정상 종료로 서버 배포 차단."""
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="https://meochuri.xyz")
    parser.add_argument("--check-api", action="store_true")
    args = parser.parse_args()
    print(f"Verified {verify(args.base_url)} published legal artifacts")
    if args.check_api:
        print(f"Verified {verify_api()} API policy presentations")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
