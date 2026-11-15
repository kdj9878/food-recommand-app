#!/usr/bin/env python3
"""로컬 PNG의 승인 상태와 게시 계획 검사. 원격 변경 없이 결과만 출력."""

import argparse
import json
from pathlib import Path
import subprocess
import sys

import food_image_publication as publication


def main(argv: list[str] | None = None) -> int:
    """승인 계획 출력. 승인·파일 검증 실패 또는 PNG 게시 시도 시 종료 코드 1."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=publication.assets.ROOT)
    parser.add_argument("--english-name", required=True)
    parser.add_argument("--request-id")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args(argv)
    try:
        root = args.root.resolve(strict=True)
        plan = publication.prepare(root, args.english_name, args.request_id)
        if args.apply:
            print("PNG 직접 게시 금지: publish_webp_food_image.py를 사용하세요.", file=sys.stderr)
            return 1
        print(json.dumps(plan, ensure_ascii=False))
        return 0
    except (ValueError, OSError, KeyError, TypeError, subprocess.SubprocessError):
        # AWS 원문 응답·인증정보·실제 대상 식별자의 로그 유출 방지
        print("승인 검사 실패: 승인 파일, 설정과 로컬 적용 이력을 확인하세요.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
