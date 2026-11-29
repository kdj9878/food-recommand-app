#!/usr/bin/env python3
"""격리된 테스트 DB의 합성 회원 SQL과 기존 HS256 계약의 테스트 토큰 생성."""

import argparse
import base64
from datetime import datetime, timedelta, timezone
import hashlib
import hmac
import json
from pathlib import Path
import re
import secrets
import uuid


def issue_token(member_id, secret, expires_at):
    """JwtTokenService와 같은 UTF-8 키·HS256·초 단위 exp 계약의 테스트 토큰."""
    def encode(value):
        raw = json.dumps(value, separators=(",", ":")).encode()
        return base64.urlsafe_b64encode(raw).rstrip(b"=").decode()

    unsigned = encode({"alg": "HS256", "typ": "JWT"}) + "." + encode(
        {"sub": str(member_id), "exp": int(expires_at.timestamp())}
    )
    signature = hmac.new(secret.encode(), unsigned.encode(), hashlib.sha256).digest()
    return unsigned + "." + base64.urlsafe_b64encode(signature).rstrip(b"=").decode()


def required_consents_sql(dataset, now):
    """합성 회원에만 기준 UTC 시각의 최신 필수 문서 동의를 멱등 추가."""
    records = [*dataset['members'], dataset['withdrawnMember']]
    ids = ','.join(f"UNHEX('{uuid.UUID(m['memberId']).hex}')" for m in records)
    if now.tzinfo is None or now.utcoffset() != timedelta(0):
        raise ValueError('UTC consent timestamp required')
    stamp = now.strftime('%Y-%m-%d %H:%M:%S.%f')
    return f'''INSERT INTO member_consents (id,decided_at,decision,consent_document_id,member_id)
WITH current_documents AS (
 SELECT d.*,ROW_NUMBER() OVER (PARTITION BY consent_type
 ORDER BY effective_at DESC,created_at DESC,id DESC) AS position
 FROM consent_documents d WHERE effective_at <= '{stamp}'
)
SELECT UUID_TO_BIN(UUID()),'{stamp}','AGREED',d.id,p.id
FROM member_profiles p CROSS JOIN current_documents d
WHERE p.id IN ({ids}) AND d.position=1 AND d.required=b'1'
AND NOT EXISTS (SELECT 1 FROM member_consents c
 WHERE c.member_id=p.id AND c.consent_document_id=d.id AND c.decision='AGREED');
'''


def prepare(output, members, policy_version, now):
    """새 디렉터리에만 파일 생성. 기존 파일·키·토큰을 읽거나 덮어쓰지 않는 계약."""
    if not 1 <= members <= 10000:
        raise ValueError("회원 수는 1~10000 범위가 필요합니다.")
    if not re.fullmatch(r"[A-Za-z0-9_.-]{1,50}", policy_version):
        raise ValueError("정책 버전은 영문·숫자·점·밑줄·하이픈 1~50자가 필요합니다.")
    if now.tzinfo is None or now.utcoffset() != timedelta(0):
        raise ValueError("기준 시각은 UTC여야 합니다.")
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    run_id = uuid.uuid4().hex
    secret = secrets.token_urlsafe(48)
    expires_at = now + timedelta(hours=3)
    dataset = {
        "runId": run_id,
        "policyVersion": policy_version,
        "issuedAt": int(now.timestamp()),
        "expiresAt": int(expires_at.timestamp()),
        "members": [],
        "withdrawnMember": None,
    }
    stamp = now.strftime("%Y-%m-%d %H:%M:%S.%f")
    statements = ["SET SESSION time_zone = '+00:00';", "START TRANSACTION;"]
    ids = []
    for index in range(members + 1):
        member_id = uuid.uuid4()
        ids.append(f"UNHEX('{member_id.hex}')")
        withdrawn = index == members
        statements.append(
            "INSERT INTO member_profiles (id, created_at, status, updated_at) "
            f"VALUES (UNHEX('{member_id.hex}'), '{stamp}', 'ACTIVE', '{stamp}');"
        )
        state = "WITHDRAWN" if withdrawn else "CONSENTED"
        withdrawn_at = f"'{stamp}'" if withdrawn else "NULL"
        statements.append(
            "INSERT INTO member_history_usage_consents "
            "(member_id, agreed_at, policy_version, state, updated_at, withdrawn_at) "
            f"VALUES (UNHEX('{member_id.hex}'), '{stamp}', '{policy_version}', "
            f"'{state}', '{stamp}', {withdrawn_at});"
        )
        record = {"memberId": str(member_id), "token": issue_token(member_id, secret, expires_at)}
        if withdrawn:
            dataset["withdrawnMember"] = record
        else:
            dataset["members"].append(record)
    statements.append(required_consents_sql(dataset, now))
    statements.append("COMMIT;")
    files = {
        "fixtures.sql": "\n".join(statements) + "\n",
        "testdata.json": json.dumps(dataset, indent=2) + "\n",
        "backend-auth.env": f"JWT_SECRET={secret}\nHISTORY_USAGE_CONSENT_POLICY_VERSION={policy_version}\n",
        "verification.sql": (
            "SET SESSION time_zone = '+00:00';\n"
            "SELECT state, policy_version, COUNT(*) AS member_count "
            "FROM member_history_usage_consents WHERE member_id IN (" + ",".join(ids) + ") "
            "GROUP BY state, policy_version;\n"
            "SELECT normalized_query, COUNT(*) AS stored_sessions "
            "FROM food_search_sessions WHERE member_id IN (" + ",".join(ids) + ") "
            f"AND normalized_query LIKE 'lt-{run_id}-%' GROUP BY normalized_query;\n"
        ),
    }
    for name, content in files.items():
        path = output / name
        with path.open("x") as stream:
            path.chmod(0o600)
            stream.write(content)
    return {"members": members, "withdrawn_members": 1, "expires_at": expires_at.isoformat()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path, help="존재하지 않는 새 디렉터리")
    parser.add_argument("--members", type=int, default=100)
    parser.add_argument("--policy-version", required=True)
    parser.add_argument("--issued-at", help="검증용 UTC ISO-8601 시각. 생략 시 현재 UTC")
    args = parser.parse_args()
    try:
        now = datetime.fromisoformat(args.issued_at.replace("Z", "+00:00")) if args.issued_at else datetime.now(timezone.utc)
        result = prepare(args.output, args.members, args.policy_version, now)
    except (ValueError, OSError) as error:
        parser.exit(2, f"준비 실패: {error}\n")
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
