#!/usr/bin/env python3
"""권한이 제한된 개인정보 지원 조회와 감사 기록의 CloudWatch 외부 전송."""
import argparse
from datetime import datetime, timezone
import fcntl
import json
import os
from pathlib import Path
import re
import stat
import subprocess
import sys
import tempfile
import uuid

GROUP = '/meochuri/prod/privacy-audit'
STREAM = 'database-audit'
REGION = 'ap-northeast-2'


def mysql(config, sql, docker=False):
    """소유자 전용 기존 MySQL 옵션 파일 사용. SQL·자격 증명·DB 오류 원문 미출력."""
    config = config.absolute()
    info = config.lstat()
    if not stat.S_ISREG(info.st_mode) or info.st_mode & 0o077 or info.st_uid != os.geteuid():
        raise ValueError('MySQL 옵션 파일은 현재 사용자 소유의 일반 파일과 권한 0600 필요')
    if docker:
        command = ['docker', 'run', '--rm', '-i', '--network', 'recommend-food-private',
                   '--mount', f'type=bind,src={config},dst=/run/privacy.cnf,readonly',
                   'mysql:8.4', 'mysql', '--defaults-extra-file=/run/privacy.cnf']
    else:
        command = ['mysql', f'--defaults-extra-file={config}']
    result = subprocess.run(command + ['--protocol=TCP', '--batch', '--raw', '--skip-column-names',
                                     '--default-character-set=utf8mb4', 'food-recommend-service'],
                            input=sql, capture_output=True, text=True, timeout=90)
    if result.returncode:
        raise ValueError('감사 DB 요청 실패: 자격 증명·권한·마이그레이션 확인 필요')
    return [json.loads(line) for line in result.stdout.splitlines() if line]


def support(config, member, scope, ticket):
    """단일 회원·허용 scope만 조회. 결과 수신 전에 DB에서 감사 기록 커밋."""
    if str(uuid.UUID(member)) != member or scope not in ('profile', 'consents', 'activity'):
        raise ValueError('회원 UUID 또는 조회 범위 확인 필요')
    if not re.fullmatch(r'[A-Z0-9][A-Z0-9-]{0,63}', ticket):
        raise ValueError('문의 번호는 영문 대문자·숫자·하이픈으로만 구성')
    return mysql(config, f"CALL privacy_support_read('{member}', '{scope}', '{ticket}');")


def aws(operation, payload):
    """로그 이벤트를 소유자 전용 임시 JSON으로 전달하고 종료 시 제거. 오류 원문 미출력."""
    # AWS CLI의 JSON 파라미터 재읽기를 지원하는 일반 파일 사용
    with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8') as request:
        json.dump(payload, request)
        request.flush()
        result = subprocess.run(['aws', 'logs', operation, '--region', REGION,
                                 '--cli-input-json', 'file://' + request.name, '--no-cli-pager'],
                                capture_output=True, text=True, timeout=45)
    if result.returncode:
        if operation == 'create-log-stream' and 'ResourceAlreadyExistsException' in result.stderr:
            return {}
        raise ValueError('CloudWatch 감사 전송 실패: 네트워크·쓰기 권한 확인 필요')
    value = json.loads(result.stdout or '{}')
    if value.get('rejectedLogEventsInfo') or value.get('rejectedEntityInfo'):
        raise ValueError('CloudWatch가 감사 이벤트를 거부하여 체크포인트 보존')
    return value


def save_cursor(path, cursor):
    """외부 전송 성공 뒤 체크포인트를 원자적으로 교체하고 디스크에 동기화."""
    with tempfile.NamedTemporaryFile(mode='w', dir=path.parent, delete=False) as stream:
        temporary = Path(stream.name)
        try:
            stream.write(str(cursor))
            stream.flush()
            os.fsync(stream.fileno())
            stream.close()
            temporary.replace(path)
            descriptor = os.open(path.parent, os.O_RDONLY)
            try:
                os.fsync(descriptor)
            finally:
                os.close(descriptor)
        finally:
            temporary.unlink(missing_ok=True)


def export(config, state, days, docker=False, now=None):
    """증분 감사 전송. 실패 시 미전송 행 보존, 재시도 중복 허용, 만료·전송 완료 행만 정리."""
    if days not in (400, 731):
        raise ValueError('감사 보관기간은 400일 또는 731일 필요')
    state.mkdir(mode=0o700, parents=True, exist_ok=True)
    if state.is_symlink() or state.stat().st_mode & 0o077 or state.stat().st_uid != os.geteuid():
        raise ValueError('체크포인트 디렉터리는 현재 사용자 소유와 권한 0700 필요')
    with (state / 'export.lock').open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        checkpoint = state / 'cursor'
        cursor = int(checkpoint.read_text()) if checkpoint.exists() else 0
        if cursor < 0:
            raise ValueError('감사 체크포인트 확인 필요')
        groups = aws('describe-log-groups', {'logGroupNamePrefix': GROUP}).get('logGroups', [])
        if not any(group.get('logGroupName') == GROUP and group.get('retentionInDays', 0) >= days for group in groups):
            raise ValueError('CloudWatch 감사 보관기간이 로컬 보관기간보다 짧음')
        aws('create-log-stream', {'logGroupName': GROUP, 'logStreamName': STREAM})
        clock = now or (lambda: datetime.now(timezone.utc))
        exported = 0
        for _ in range(20):
            records = mysql(config, f'CALL privacy_audit_export({cursor});', docker)
            if not records:
                break
            ids = [record['id'] for record in records]
            if any(not isinstance(value, int) or value <= cursor for value in ids) or ids != sorted(set(ids)):
                raise ValueError('감사 전송 순서 확인 필요')
            # 장기 장애 후 재전송도 수용: CloudWatch 시각은 전송 시각, 원래 UTC 시각은 본문에 보존
            timestamp = int(clock().timestamp() * 1000)
            events = [{'timestamp': timestamp, 'message': json.dumps(dict(type='access', **record), ensure_ascii=True)}
                      for record in records]
            aws('put-log-events', {'logGroupName': GROUP, 'logStreamName': STREAM, 'logEvents': events})
            save_cursor(checkpoint, ids[-1])
            cursor = ids[-1]
            exported += len(records)
        mysql(config, f'CALL privacy_audit_prune({cursor}, {days});', docker)
        aws('put-log-events', {'logGroupName': GROUP, 'logStreamName': STREAM, 'logEvents': [{
            'timestamp': int(clock().timestamp() * 1000),
            'message': json.dumps({'type': 'heartbeat', 'exported': exported, 'cursor': cursor})}]})
        return exported


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--defaults-file', type=Path, required=True,
                        help='기존 0600 MySQL 옵션 파일. 공유 서비스·root 계정 사용 금지')
    commands = parser.add_subparsers(dest='action', required=True)
    read = commands.add_parser('read')
    read.add_argument('--member', required=True)
    read.add_argument('--scope', choices=('profile', 'consents', 'activity'), required=True)
    read.add_argument('--ticket', required=True, help='개인정보 없는 작업 트래커/문의 식별 번호')
    send = commands.add_parser('export')
    send.add_argument('--state', type=Path, default=Path('/var/lib/meochuri-privacy-audit'))
    send.add_argument('--retention-days', type=int, choices=(400, 731), default=400)
    send.add_argument('--docker', action='store_true')
    args = parser.parse_args()
    try:
        if args.action == 'read':
            if not sys.stdout.isatty():
                raise ValueError('개인정보 결과는 터미널에서만 열람 가능. 파일 저장·파이프 출력 금지')
            rows = support(args.defaults_file, args.member, args.scope, args.ticket)
            for row in rows:
                print(json.dumps(row, ensure_ascii=False))
        else:
            count = export(args.defaults_file, args.state, args.retention_days, args.docker)
            print(f'감사 외부 전송 완료: {count}건')
        return 0
    except (ValueError, OSError, subprocess.SubprocessError):
        print('개인정보 지원 작업 실패. 입력·권한·DB·CloudWatch 상태 확인 필요. 원문 출력 생략.', file=sys.stderr)
        return 1


if __name__ == '__main__':
    sys.exit(main())
