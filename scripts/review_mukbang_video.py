#!/usr/bin/env python3
"""검수 결과의 MySQL 적용문 생성. DB 연결·영상 자동 승인·SQL 자동 실행 없음."""

import argparse


def review_sql(row_id: int, expected_version: int, decision: str, note: str) -> str:
    """조회한 행 ID·버전과 실제 검수 근거로 단일 행 수정문 생성."""
    if row_id < 1 or expected_version < 0:
        raise ValueError("row-id must be positive and expected-version must not be negative")
    if decision not in ("PENDING", "APPROVED", "BLOCKED"):
        raise ValueError("invalid review decision")
    if not note or not note.strip() or len(note) > 500:
        raise ValueError("note must contain 1 to 500 characters")
    encoded_note = note.strip().encode("utf-8").hex()
    approval_guard = ""
    if decision == "APPROVED":
        approval_guard = "\n  AND youtube_age_restriction = 'NOT_RESTRICTED' AND safety_checked_at IS NOT NULL"
    return f"""-- 실제 영상·제목·썸네일 검수 후 사용. affected_rows=0이면 재조회·재검수 필요.
START TRANSACTION;
UPDATE mukbang_videos
SET review_status = '{decision}', review_note = CONVERT(X'{encoded_note}' USING utf8mb4),
    reviewed_at = UTC_TIMESTAMP(6), version = version + 1
WHERE id = {row_id} AND version = {expected_version}{approval_guard};
SELECT ROW_COUNT() AS affected_rows;
COMMIT;
"""


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--row-id", type=int, required=True)
    parser.add_argument("--expected-version", type=int, required=True)
    parser.add_argument("--decision", choices=("PENDING", "APPROVED", "BLOCKED"), required=True)
    parser.add_argument("--note", required=True, help="개인정보 없이 검수 근거만 입력")
    args = parser.parse_args()
    try:
        print(review_sql(args.row_id, args.expected_version, args.decision, args.note), end="")
    except ValueError as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
