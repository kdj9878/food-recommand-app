#!/usr/bin/env python3
"""운영 실행 이력을 읽어 매일 09:00 Asia/Seoul 기준의 SES 보고서 생성·발송."""
from __future__ import annotations

import argparse
import base64
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from email.message import EmailMessage
from email.policy import SMTP
import fcntl
import json
import math
import os
from pathlib import Path
import re
import selectors
import subprocess
import sys
import tempfile
import time
from zoneinfo import ZoneInfo

UTC = timezone.utc
KST = ZoneInfo('Asia/Seoul')
JOBS = (
    ('mukbangVideoCollectionJob', '먹방 영상 수집', 'MUKBANG_COLLECTION', '0 0 3 * * *', True),
    ('mukbangSearchResultRetentionJob', '먹방 검색 결과 정리', 'MUKBANG_SEARCH_RESULT_RETENTION', '0 0 4 * * *', True),
    ('foodSearchPreferenceAggregationJob', '검색 선호도 집계', 'FOOD_SEARCH_PREFERENCE_AGGREGATION', '0 0 5 * * *', True),
    ('foodRecommendationQualityAggregationJob', '추천 품질 집계', 'FOOD_RECOMMENDATION_QUALITY_AGGREGATION', '0 30 5 * * *', True),
    ('foodSearchHistoryRetentionJob', '검색 이력 정리', 'FOOD_SEARCH_HISTORY_RETENTION', '0 0 6 * * *', True),
    ('foodRecommendationQualityRetentionJob', '추천 품질 보존 정리', 'FOOD_RECOMMENDATION_QUALITY_RETENTION', '0 30 6 * * *', True),
    ('memberTombstoneRetentionJob', '탈퇴 회원 표식 정리', 'MEMBER_TOMBSTONE_RETENTION', '0 0 7 * * *', True),
    ('memberRefreshTokenRetentionJob', '인증 감사 기록 정리', 'MEMBER_REFRESH_TOKEN_RETENTION', '0 30 7 * * *', True),
    ('appleTokenRevocationJob', 'Apple 토큰 철회', 'APPLE_TOKEN_REVOCATION', '0 * * * * *', True),
    ('appleCredentialReencryptionJob', 'Apple 자격 증명 재암호화', 'APPLE_CREDENTIAL_REENCRYPTION', '0 */5 * * * *', False),
)
BACKLOG_METRIC = 'recommend_food_data_lifecycle_backlog'
METADATA_LIMIT = 20000
FAILED_STATUSES = ('FAILED', 'STOPPED', 'ABANDONED', 'UNKNOWN')
LOG_LIMIT = 10000
BACKEND_LOG_BYTE_LIMIT = 64 * 1024 * 1024
BACKEND_LOG_LINE_LIMIT = 1024 * 1024
BACKEND_LOG_TIMEOUT = 20
BACKEND_SAMPLE_LIMIT = 20
PROCESSING_METRICS = {
    'mukbangVideoCollectionStep': {'selectedFoods': '선택 음식', 'processedFoods': '수집 음식', 'upsertedVideos': '영상 연결 upsert'},
    'mukbangSearchResultRetentionStep': {'deletedResults': '검색 결과 삭제'},
    'foodSearchPreferenceConsentCleanupStep': {'cleanedMembers': '미동의 정리 회원'},
    'foodSearchPreferenceAggregationStep': {'processedMembers': '처리 회원', 'savedAggregates': '집계 저장', 'consentExcludedMembers': '동의 제외 회원'},
    'foodRecommendationQualityAggregationStep': {'exposures': '입력 노출', 'selections': '입력 선택', 'savedAggregates': '집계 저장'},
    'foodSearchHistoryRetentionStep': {'deletedExposures': '노출 삭제', 'deletedSelections': '선택 삭제', 'deletedSessions': '세션 삭제'},
    'foodRecommendationQualityRetentionStep': {'deletedAggregates': '집계 삭제'},
    'memberTombstoneRetentionStep': {'deletedMembers': '회원 삭제'},
    'memberRefreshTokenRetentionStep': {'deletedTokens': '인증 감사 기록 삭제'},
    'appleTokenRevocationStep': {'selectedJobs': '조회 작업', 'succeeded': '철회 성공', 'retryScheduled': '재시도 예정', 'exhausted': '소진', 'excluded': '처리 제외', 'executionErrors': '예상 밖 오류'},
    'appleCredentialReencryptionStep': {'reencryptedCredentials': '재암호화'},
}
LOG_HEADER = re.compile(r'^\d{4}-\d\d-\d\d[T ]\d\d:\d\d:\d\d[\d.,:+Z-]*\s+'
                        r'(TRACE|DEBUG|INFO|WARN|ERROR|FATAL)\b')
EXCEPTION_LINE = re.compile(r'^\s*((?:Caused by: |Suppressed: )?)'
                            r'((?:[A-Za-z_$][\w$]*\.)+[A-Z_$][\w$]*)(?=:\s|$)')
SES_ERROR_CODES = frozenset(('AccessDenied', 'AccessDeniedException', 'MessageRejected',
                            'BadRequestException', 'TooManyRequestsException', 'AccountSuspendedException',
                            'SendingPausedException', 'MailFromDomainNotVerifiedException',
                            'NotFoundException', 'LimitExceededException'))


class ReportError(Exception):
    """명령·자격 증명·원본 응답을 포함하지 않는 운영자용 오류."""

    def __init__(self, message, *, code=None):
        super().__init__(message)
        self.code = code


def run(arguments, *, input=None, timeout=20, env=None):
    """출력을 메모리에서만 처리하며 실패한 외부 명령의 원문은 노출하지 않음."""
    try:
        result = subprocess.run(arguments, input=input, capture_output=True, text=True,
                                timeout=timeout, env=env, check=False)
    except (OSError, subprocess.TimeoutExpired):
        raise ReportError('외부 명령 실행 실패 또는 시간 초과') from None
    if result.returncode:
        if arguments[:3] == ['aws', 'sesv2', 'send-email']:
            match = re.search(r'An error occurred \(([A-Za-z]+)\)', result.stderr)
            if match and match[1] in SES_ERROR_CODES:
                code = match[1]
                reason = 'SES 오류 코드: ' + code
                if code in ('AccessDenied', 'AccessDeniedException') and 'ses:SendRawEmail' in result.stderr:
                    reason += ' (ses:SendRawEmail 권한 확인 필요)'
                raise ReportError(reason, code=code)
        raise ReportError('외부 명령 실패: 서버 상태·권한·연결 확인 필요')
    return result.stdout


def period(now):
    """가장 최근 한국시간 09:00까지의 닫힌 보고 구간 [시작, 종료)."""
    end = now.astimezone(KST).replace(hour=9, minute=0, second=0, microsecond=0)
    if end > now:
        end -= timedelta(days=1)
    return end.astimezone(UTC) - timedelta(days=1), end.astimezone(UTC)


def metadata_sql(start, batch_zone):
    """읽기 전용 일관된 스냅샷에서 실행·Step 집계 JSON 조회. 오류 메시지·파라미터 제외."""
    since = start.astimezone(batch_zone).strftime('%Y-%m-%d %H:%M:%S')
    names = ','.join("'" + job[0] + "'" for job in JOBS)
    return f"""SET SESSION time_zone='+00:00';
SET SESSION MAX_EXECUTION_TIME=5000;
SET TRANSACTION READ ONLY;
START TRANSACTION WITH CONSISTENT SNAPSHOT;
WITH latest AS (
 SELECT i.JOB_NAME, MAX(e.JOB_EXECUTION_ID) AS latest_id,
 MAX(CASE WHEN e.STATUS='COMPLETED' THEN e.JOB_EXECUTION_ID END) AS success_id
 FROM BATCH_JOB_EXECUTION e JOIN BATCH_JOB_INSTANCE i USING (JOB_INSTANCE_ID)
 WHERE i.JOB_NAME IN ({names}) GROUP BY i.JOB_NAME
), selected AS (
 SELECT e.*, i.JOB_NAME FROM BATCH_JOB_EXECUTION e
 JOIN BATCH_JOB_INSTANCE i USING (JOB_INSTANCE_ID) JOIN latest l ON l.JOB_NAME=i.JOB_NAME
 WHERE e.CREATE_TIME >= '{since}' OR e.END_TIME >= '{since}'
 OR e.JOB_EXECUTION_ID IN (l.latest_id,l.success_id)
 OR (e.END_TIME IS NULL AND e.STATUS IN ('STARTING','STARTED','STOPPING'))
), steps AS (
 SELECT s.JOB_EXECUTION_ID, SUM(s.READ_COUNT) AS read_rows, SUM(s.WRITE_COUNT) AS write_rows,
 SUM(COALESCE(s.READ_SKIP_COUNT,0)+COALESCE(s.WRITE_SKIP_COUNT,0)+COALESCE(s.PROCESS_SKIP_COUNT,0)) AS skips,
 SUM(s.ROLLBACK_COUNT) AS rollbacks
 FROM BATCH_STEP_EXECUTION s JOIN selected e USING (JOB_EXECUTION_ID) GROUP BY s.JOB_EXECUTION_ID
)
SELECT JSON_OBJECT('kind','job','name',e.JOB_NAME,'id',e.JOB_EXECUTION_ID,'status',e.STATUS,
 'createdAt',DATE_FORMAT(e.CREATE_TIME,'%Y-%m-%dT%H:%i:%s.%f'),
 'startedAt',DATE_FORMAT(e.START_TIME,'%Y-%m-%dT%H:%i:%s.%f'),
 'endedAt',DATE_FORMAT(e.END_TIME,'%Y-%m-%dT%H:%i:%s.%f'),
 'read',COALESCE(s.read_rows,0),'write',COALESCE(s.write_rows,0),'skip',COALESCE(s.skips,0),
 'rollback',COALESCE(s.rollbacks,0))
 FROM selected e LEFT JOIN steps s USING (JOB_EXECUTION_ID)
 ORDER BY e.JOB_EXECUTION_ID DESC LIMIT {METADATA_LIMIT + 1};
ROLLBACK;
"""


def processing_sql(start, batch_zone):
    """종료 실행의 실제 Step과 업무 처리 결과 조회. 결과 누락도 LEFT JOIN으로 보존."""
    since = start.astimezone(batch_zone).strftime('%Y-%m-%d %H:%M:%S')
    names = ','.join("'" + job[0] + "'" for job in JOBS)
    return f"""SET SESSION MAX_EXECUTION_TIME=5000;
SET TRANSACTION READ ONLY;
START TRANSACTION WITH CONSISTENT SNAPSHOT;
SELECT JSON_OBJECT('executionId',e.JOB_EXECUTION_ID,'stepId',s.STEP_EXECUTION_ID,
 'stepName',s.STEP_NAME,'stepStatus',s.STATUS,
 'recordingStatus',r.recording_status,'metrics',r.metrics,'skipReason',r.skip_reason)
 FROM BATCH_JOB_EXECUTION e JOIN BATCH_JOB_INSTANCE i USING (JOB_INSTANCE_ID)
 JOIN BATCH_STEP_EXECUTION s USING (JOB_EXECUTION_ID)
 LEFT JOIN batch_step_processing_results r ON r.step_execution_id=s.STEP_EXECUTION_ID
 WHERE i.JOB_NAME IN ({names}) AND e.END_TIME >= '{since}'
 ORDER BY e.JOB_EXECUTION_ID,s.STEP_EXECUTION_ID LIMIT {METADATA_LIMIT + 1};
ROLLBACK;
"""


def counts_sql(start, end):
    """UTC DATETIME 기준의 최근 갱신 영상 수와 Apple 처리 대기 건수. 원본 식별자는 제외."""
    lower, upper = (t.astimezone(UTC).strftime('%Y-%m-%d %H:%M:%S') for t in (start, end))
    return f"""SET SESSION time_zone='+00:00';
SET SESSION MAX_EXECUTION_TIME=5000;
SET TRANSACTION READ ONLY;
START TRANSACTION WITH CONSISTENT SNAPSHOT;
SELECT JSON_OBJECT('kind','counts','videos',
 (SELECT COUNT(*) FROM mukbang_videos WHERE last_collected_at >= '{lower}' AND last_collected_at < '{upper}'),
 'foods',(SELECT COUNT(DISTINCT food_id) FROM mukbang_videos WHERE last_collected_at >= '{lower}' AND last_collected_at < '{upper}'),
 'applePending',(SELECT COUNT(*) FROM apple_token_revocation_jobs WHERE status='PENDING'),
 'appleExhausted',(SELECT COUNT(*) FROM apple_token_revocation_jobs WHERE status='EXHAUSTED'));
ROLLBACK;
"""


def failure_sql(identifiers):
    """선택된 비정상 종료 실행과 Step의 오류를 읽기 전용으로 조회."""
    if not identifiers or any(type(value) is not int or value <= 0 for value in identifiers):
        raise ReportError('실패 실행 ID가 올바르지 않음')
    ids = ','.join(str(value) for value in identifiers)
    return f"""SET SESSION MAX_EXECUTION_TIME=5000;
SET TRANSACTION READ ONLY;
START TRANSACTION WITH CONSISTENT SNAPSHOT;
SELECT JSON_OBJECT('id',e.JOB_EXECUTION_ID,'exitCode',e.EXIT_CODE,'exitMessage',e.EXIT_MESSAGE,
 'stepId',s.STEP_EXECUTION_ID,'stepName',s.STEP_NAME,'stepStatus',s.STATUS,
 'stepExitCode',s.EXIT_CODE,'stepExitMessage',s.EXIT_MESSAGE,
 'read',s.READ_COUNT,'write',s.WRITE_COUNT,'rollback',s.ROLLBACK_COUNT)
 FROM BATCH_JOB_EXECUTION e LEFT JOIN BATCH_STEP_EXECUTION s USING (JOB_EXECUTION_ID)
 WHERE e.JOB_EXECUTION_ID IN ({ids})
 ORDER BY e.JOB_EXECUTION_ID,s.STEP_EXECUTION_ID LIMIT {METADATA_LIMIT + 1};
ROLLBACK;
"""


def failed_executions(data, zone):
    """보고 구간의 실패와 복구되지 않은 최신 비정상 종료 선택. 실행 중은 대상 제외."""
    start, end = (parse_time(data[key], UTC) for key in ('start', 'end'))
    rows = data['jobs'] or []
    latest = {}
    for row in rows:
        if row['name'] not in latest or row['id'] > latest[row['name']]['id']:
            latest[row['name']] = row
    selected = []
    for row in rows:
        if row['status'] not in FAILED_STATUSES:
            continue
        finished = parse_time(row['endedAt'] or row['createdAt'], zone)
        if start <= finished < end or row == latest[row['name']]:
            selected.append(row)
    return selected


def diagnostic_trace(value):
    """자유 형식 메시지·SQL·값을 보내지 않고 예외 타입과 Java 스택 위치만 추출."""
    lines = []
    for line in (value or '').splitlines()[:200]:
        exception = EXCEPTION_LINE.match(line)
        frame = re.fullmatch(r'\s*(at [\w.$/<>]+\((?:[\w.$]+\.java:\d+|Native Method|Unknown Source)\))\s*', line)
        omitted = re.fullmatch(r'\s*(\.\.\. \d+ (?:more|common frames omitted))\s*', line)
        if exception:
            lines.append(exception[1] + exception[2] + ': [메시지 값 생략]')
        elif frame or omitted:
            lines.append((frame or omitted)[1])
    return '\n'.join(lines) or '[예외 스택 없음 또는 자유 형식 메시지 생략]'


def docker_log_lines(output):
    """본문의 유니코드 개행 구분자를 보존하고 Docker의 LF 단위로 행 분리."""
    return output.removesuffix('\n').split('\n') if output else []


def parse_docker_timestamp(value):
    """Docker UTC 시각을 Python 3.9와 호환되는 마이크로초 정밀도로 해석."""
    if value.endswith('Z'):
        # Python 3.9에서도 읽을 수 있도록 Docker 시각 형식 정규화
        value = re.sub(r'(\.\d{6})\d{1,3}$', r'\1', value[:-1]) + '+00:00'
    return parse_time(value, UTC)


def first_exception(output, execution, zone, step_names):
    """Docker 시각으로 실행 구간을 좁혀 최초 예외 스택 후보 추출. 인과관계는 별도 표시."""
    lower = parse_time(execution['startedAt'] or execution['createdAt'], zone)
    upper = parse_time(execution['endedAt'], zone)
    if upper is None:
        return {'status': '종료 시각 없음: 로그 구간 확인 불가'}
    blocks = []
    current = None
    for line in docker_log_lines(output):
        stamp, separator, message = line.partition(' ')
        try:
            instant = parse_docker_timestamp(stamp)
        except ValueError:
            continue
        if not separator or not lower <= instant <= upper:
            continue
        # Docker는 스택의 각 행에도 시각을 붙이므로 애플리케이션 로그 헤더로 구분
        if re.match(r'\d{4}-\d\d-\d\d[T ]', message):
            current = {'at': instant.isoformat(), 'lines': [message]}
            blocks.append(current)
        elif current is not None:
            current['lines'].append(message)
    candidates = [block for block in blocks if any(
        EXCEPTION_LINE.match(line)
        for line in block['lines'])]
    if not candidates:
        return {'status': '예외 스택 없음: 로그 보존·컨테이너 교체·수집 한도 확인 필요'}
    related = [block for block in candidates if any(
        name in block['lines'][0] for name in [execution['name'], *step_names])]
    block = (related or candidates)[0]
    return {'status': 'Job/Step 이름 일치 블록의 최초 예외 후보' if related else '동일 실행 시간대 최초 예외 후보: 실행 연관 미확인',
            'at': block['at'], 'trace': diagnostic_trace('\n'.join(block['lines'][1:]))}


def collect_failures(data, now, zone, app_project, infra_project):
    """요약과 분리된 첨부용 진단 수집. 일부 조회 실패도 명시하고 다른 진단은 보존."""
    executions = failed_executions(data, zone)
    if not executions:
        return None
    result = {'executions': [], 'errors': [],
              'logScope': f'현재 Batch 컨테이너 Docker 로그의 마지막 {LOG_LIMIT}행. 최초 예외는 수집 범위 내 후보이며 동시 Job과의 인과관계 확인 필요.',
              'redaction': 'EXIT_MESSAGE와 로그는 예외 타입·스택 위치만 포함. 자유 형식 메시지·SQL·식별자·자격 증명 값 생략.'}
    details, output = [], None
    try:
        details = query(container(infra_project, 'mysql'), failure_sql([row['id'] for row in executions]))
    except ReportError:
        result['errors'].append('실패 Job/Step EXIT_MESSAGE 조회 실패')
    try:
        batch = container(app_project, 'batch')
        since = min(parse_time(row['startedAt'] or row['createdAt'], zone) for row in executions)
        # Docker stderr의 애플리케이션 로그도 포함. 컨테이너 ID와 시각은 검증된 값만 전달
        output = run(['sh', '-c', 'exec docker logs --timestamps --tail "$1" --since "$2" --until "$3" "$4" 2>&1',
                      'batch-diagnostics', str(LOG_LIMIT), since.isoformat(), now.isoformat(), batch], timeout=20)
    except ReportError:
        result['errors'].append('Batch 컨테이너 로그 조회 실패')
    labels = {job[0]: job[1] for job in JOBS}
    for execution in executions:
        item = {key: execution[key] for key in ('name', 'id', 'status', 'createdAt', 'startedAt', 'endedAt')}
        item.update(label=labels[execution['name']], metadataTimeZone=str(zone), steps=[])
        for detail in details:
            if detail['id'] != execution['id']:
                continue
            item['exitCode'] = detail['exitCode'] if detail['exitCode'] in FAILED_STATUSES else '[기타 또는 없음]'
            item['EXIT_MESSAGE'] = diagnostic_trace(detail['exitMessage'])
            if detail['stepId'] is not None:
                step_name = detail['stepName']
                item['steps'].append({
                    'id': detail['stepId'], 'name': step_name if re.fullmatch(r'[A-Za-z0-9_]{1,100}', step_name or '') else '[비표준 Step 이름 생략]',
                    'status': detail['stepStatus'] if detail['stepStatus'] in (*FAILED_STATUSES, 'COMPLETED', 'STARTED', 'STARTING', 'STOPPING') else '[기타 또는 없음]',
                    'exitCode': detail['stepExitCode'] if detail['stepExitCode'] in (*FAILED_STATUSES, 'COMPLETED') else '[기타 또는 없음]',
                    'EXIT_MESSAGE': diagnostic_trace(detail['stepExitMessage']),
                    **{key: detail[key] for key in ('read', 'write', 'rollback')}})
        item['firstException'] = first_exception(output, execution, zone, [step['name'] for step in item['steps']]) if output is not None else {'status': '로그 조회 실패'}
        result['executions'].append(item)
    return result


def container(project, service):
    ids = run(['docker', 'ps', '--all', '--filter', f'label=com.docker.compose.project={project}',
               '--filter', f'label=com.docker.compose.service={service}', '--format', '{{.ID}}']).split()
    if len(ids) != 1 or not re.fullmatch('[0-9a-f]{12,64}', ids[0]):
        raise ReportError('대상 서비스 컨테이너를 하나로 식별할 수 없음')
    return ids[0]


def stream_log_lines(arguments, *, timeout=BACKEND_LOG_TIMEOUT):
    """제한된 메모리로 stdout/stderr의 LF 행 수집. 실패 전 전달된 행은 보존."""
    deadline = time.monotonic() + timeout
    try:
        with subprocess.Popen(arguments, stdout=subprocess.PIPE, stderr=subprocess.STDOUT) as process:
            try:
                with selectors.DefaultSelector() as selector:
                    selector.register(process.stdout, selectors.EVENT_READ)
                    pending, total = b'', 0
                    while True:
                        remaining = deadline - time.monotonic()
                        if remaining <= 0 or not selector.select(remaining):
                            raise ReportError('Backend 로그 수집 시간 한도 초과')
                        chunk = os.read(process.stdout.fileno(), max(1, min(65536, BACKEND_LOG_BYTE_LIMIT - total)))
                        if not chunk:
                            break
                        total += len(chunk)
                        if total > BACKEND_LOG_BYTE_LIMIT:
                            raise ReportError('Backend 로그 수집 바이트 한도 초과', code='LogLimitExceeded')
                        rows = (pending + chunk).split(b'\n')
                        pending = rows.pop()
                        for row in rows:
                            if len(row) > BACKEND_LOG_LINE_LIMIT:
                                raise ReportError('Backend 로그 한 행 크기 한도 초과', code='LogLimitExceeded')
                            yield row.decode('utf-8')
                        if len(pending) > BACKEND_LOG_LINE_LIMIT:
                            raise ReportError('Backend 로그 한 행 크기 한도 초과', code='LogLimitExceeded')
                    if pending:
                        yield pending.decode('utf-8')
                    if process.wait(timeout=max(0, deadline - time.monotonic())):
                        raise ReportError('Backend 로그 조회 명령 실패')
            finally:
                # 소비 중단·시간 초과에도 Docker 조회 프로세스를 남기지 않도록 종료
                if process.poll() is None:
                    process.kill()
    except (OSError, UnicodeError, subprocess.TimeoutExpired):
        raise ReportError('Backend 로그 수집 실패: 연결·인코딩·시간 한도 확인 필요') from None


def collect_backend_errors(identifier, start, end):
    """보고 구간의 ERROR 헤더 집계와 민감한 값을 제외한 진단 수집."""
    result = {'start': start.isoformat(), 'end': end.isoformat(), 'count': None,
              'samples': [], 'errors': [], 'truncated': False, 'coverage': 'unavailable',
              'containerCreatedAt': None, 'collectedLines': 0,
              'logScope': '현재 Backend 컨테이너의 보고 구간 Docker stdout/stderr. '
                          '최대 20초·64MiB·행당 1MiB. 교체·회전·삭제 전 기록 보존은 확인 불가.',
              'redaction': '시각·레벨·예외 타입·Java 스택 위치만 포함. 메시지·URL·requestId·SQL·식별자는 생략.'}
    if identifier is None:
        result['errors'].append('Backend 컨테이너 식별 실패: 오류 로그 확인 불가')
        return result
    try:
        created = parse_docker_timestamp(run(['docker', 'inspect', '--format', '{{.Created}}', identifier]).strip())
        result['containerCreatedAt'] = created.isoformat()
        if created > start:
            result['errors'].append('Backend 컨테이너가 보고 시작 이후 생성됨: 이전 컨테이너 로그 확인 불가')
    except (ReportError, ValueError):
        result['errors'].append('Backend 컨테이너 생성 시각 확인 불가')
    result['count'] = 0
    current = None
    try:
        for line in stream_log_lines(['docker', 'logs', '--timestamps', '--since', start.isoformat(),
                                      '--until', end.isoformat(), identifier]):
            result['collectedLines'] += 1
            stamp, separator, message = line.partition(' ')
            try:
                instant = parse_docker_timestamp(stamp)
                if not separator:
                    raise ValueError()
                if not start <= instant < end:
                    current = None
                    continue
            except (ValueError, TypeError):
                if '일부 로그 시각 해석 실패: 전체 오류 여부 확인 필요' not in result['errors']:
                    result['errors'].append('일부 로그 시각 해석 실패: 전체 오류 여부 확인 필요')
                current = None
                continue
            message = re.sub(r'\x1b\[[0-9;]*m', '', message)
            header = LOG_HEADER.match(message)
            if header:
                current = None
                if header[1] in ('ERROR', 'FATAL'):
                    result['count'] += 1
                    if len(result['samples']) < BACKEND_SAMPLE_LIMIT:
                        current = {'at': instant.isoformat(), 'level': header[1], 'lines': []}
                        result['samples'].append(current)
            elif current is not None and len(current['lines']) < 200:
                current['lines'].append(message)
    except ReportError as error:
        result['errors'].append(str(error))
        result['truncated'] = error.code == 'LogLimitExceeded'
        if not result['collectedLines']:
            result['count'] = None
    result['coverage'] = ('unavailable' if result['count'] is None else
                          'incomplete' if result['errors'] else 'unverified')
    for item in result['samples']:
        item['trace'] = diagnostic_trace('\n'.join(item.pop('lines')))
    return result


def query(mysql, sql):
    shell = 'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" --batch --raw --skip-column-names --connect-timeout=5 --default-character-set=utf8mb4'
    output = run(['docker', 'exec', '-i', mysql, 'sh', '-c', shell], input=sql, timeout=30)
    try:
        rows = [json.loads(line) for line in output.splitlines() if line.strip()]
    except ValueError:
        raise ReportError('DB 집계 응답을 해석할 수 없음') from None
    if len(rows) > METADATA_LIMIT or any(not isinstance(row, dict) for row in rows):
        raise ReportError('DB 집계 결과가 허용 범위를 벗어남')
    return rows


def job_settings(batch):
    # 비밀값이 없는 활성화·cron 설정만 컨테이너에서 조회
    fields = []
    for _, _, prefix, cron, enabled in JOBS:
        fields.extend([f'"${{{prefix}_ENABLED-{str(enabled).lower()}}}"', f'"${{{prefix}_CRON-{cron}}}"'])
    values = run(['docker', 'exec', batch, 'sh', '-c', "printf '%s\\n' " + ' '.join(fields)]).splitlines()
    if len(values) != 2 * len(JOBS):
        raise ReportError('배치 일정 설정을 확인할 수 없음')
    result = {}
    for index, (name, _, _, _, _) in enumerate(JOBS):
        enabled, cron = values[index * 2:index * 2 + 2]
        if enabled.lower() not in ('true', 'false'):
            raise ReportError('배치 활성화 설정이 올바르지 않음')
        result[name] = {'enabled': enabled.lower() == 'true', 'cron': cron}
    return result


def backlog(batch):
    # 현재 프로세스가 마지막으로 측정한 gauge만 사용. 누적 counter를 하루 처리량으로 해석하지 않음
    output = run(['docker', 'exec', batch, 'wget', '-q', '-O', '-', 'http://127.0.0.1:8081/actuator/prometheus'])
    values = {}
    pattern = re.compile(r'^' + BACKLOG_METRIC + r'\{([^}]*)\}\s+(\S+)')
    for line in output.splitlines():
        match = pattern.match(line)
        if not match:
            continue
        kind = re.search(r'(?:^|,)data_type="([a-z_]+)"(?:,|$)', match[1])
        try:
            value = float(match[2])
        except ValueError:
            raise ReportError('적체 지표 값이 올바르지 않음') from None
        if not kind or not math.isfinite(value) or value < 0 or not value.is_integer():
            raise ReportError('적체 지표 값이 올바르지 않음')
        values[kind[1]] = int(value)
    if not values:
        raise ReportError('적체 지표가 제공되지 않음')
    return values


def health(identifier):
    template = '{"running":{{json .State.Running}},"health":{{if .State.Health}}{{json .State.Health.Status}}{{else}}null{{end}}}'
    try:
        value = json.loads(run(['docker', 'inspect', '--format', template, identifier]))
        if type(value['running']) is not bool:
            raise ValueError()
        return '정상' if value['running'] and value['health'] == 'healthy' else '실행 중·health 확인 불가' if value['running'] and value['health'] is None else '비정상'
    except (ValueError, KeyError, TypeError):
        raise ReportError('서비스 상태를 해석할 수 없음') from None


def collect(now, batch_zone, app_project, infra_project, *, metadata_zone=None):
    start, end = period(now)
    data = {'collectedAt': now.isoformat(), 'start': start.isoformat(), 'end': end.isoformat(),
            'jobs': None, 'settings': None, 'counts': None, 'backlog': None, 'processingResults': None,
            'services': {}, 'errors': []}
    identifiers = {}
    for name, project in [('backend', app_project), ('batch', app_project), ('mysql', infra_project)]:
        try:
            identifiers[name] = container(project, name)
            data['services'][name] = health(identifiers[name])
        except ReportError:
            data['services'][name] = '조회 불가'
            data['errors'].append(f'{name}: 서비스 상태 조회 실패')
    data['backendErrors'] = collect_backend_errors(identifiers.get('backend'), start, end)
    if 'batch' in identifiers:
        for key, action in [('settings', job_settings), ('backlog', backlog)]:
            try:
                data[key] = action(identifiers['batch'])
            except ReportError:
                data['errors'].append(f'{key}: 조회 실패')
    if 'mysql' in identifiers:
        try:
            data['jobs'] = query(identifiers['mysql'], metadata_sql(start, metadata_zone or batch_zone))
        except ReportError:
            data['errors'].append('배치 실행 이력: 조회 실패')
        try:
            rows = query(identifiers['mysql'], counts_sql(start, end))
            if len(rows) != 1:
                raise ReportError('DB 건수 집계 응답 누락')
            data['counts'] = rows[0]
        except ReportError:
            data['errors'].append('처리량·대기 건수: 조회 실패')
        try:
            data['processingResults'] = query(identifiers['mysql'], processing_sql(start, metadata_zone or batch_zone))
        except ReportError:
            data['errors'].append('배치 업무 처리량: 조회 실패')
    return data


def parse_time(value, zone):
    if value is None:
        return None
    result = datetime.fromisoformat(value)
    return (result.replace(tzinfo=zone) if result.tzinfo is None else result).astimezone(UTC)


def last_due(cron, now, zone):
    """현재 운영의 매일·매분·N분 간격 cron 지원. 기타 표현식은 확인 불가로 보고."""
    fields = cron.split()
    if len(fields) != 6 or fields[0] != '0' or fields[3:] != ['*', '*', '*']:
        raise ReportError('지원 범위를 벗어난 cron: 일정 확인 필요')
    local = (now - timedelta(minutes=10)).astimezone(zone).replace(second=0, microsecond=0)
    minute, hour = fields[1:3]
    if minute.isdigit() and hour.isdigit() and 0 <= int(minute) < 60 and 0 <= int(hour) < 24:
        due = local.replace(hour=int(hour), minute=int(minute))
        return (due if due <= local else due - timedelta(days=1)).astimezone(UTC)
    if hour == '*' and (minute == '*' or re.fullmatch(r'\*/(?:[1-9]|[1-5][0-9])', minute)):
        interval = 1 if minute == '*' else int(minute[2:])
        return local.replace(minute=local.minute - local.minute % interval).astimezone(UTC)
    raise ReportError('지원 범위를 벗어난 cron: 일정 확인 필요')


def processing_summary(executions, results, *, partial=False):
    """측정한 0, 과거 미집계, 불완전 기록과 작업 생략을 구분하며 실행별 처리량 합산."""
    prefix = '실패·중단 실행의 커밋된 부분 처리량' if partial else '구간 내 완료 실행 처리량'
    if not executions:
        return [f'  {prefix}: 해당 실행 없음'], False
    if results is None:
        return [f'  {prefix}: 확인 불가'], True
    totals, missing, incomplete, skipped = {}, 0, 0, 0
    seen, by_execution, unmeasured = set(), {}, set()
    for row in results:
        by_execution.setdefault(row.get('executionId'), []).append(row)
    for execution in executions:
        steps = by_execution.get(execution['id'], [])
        if not steps:
            missing += 1
        for row in steps:
            if type(row.get('stepId')) is not int or row['stepId'] <= 0 or row['stepId'] in seen:
                incomplete += 1
                continue
            seen.add(row.get('stepId'))
            metrics, labels = row.get('metrics'), PROCESSING_METRICS.get(row.get('stepName'))
            if metrics is None and row.get('recordingStatus') is None:
                missing += 1
                continue
            if labels is None or not isinstance(metrics, dict):
                incomplete += 1
                continue
            state = row.get('recordingStatus')
            row_incomplete = False
            if (state == 'SKIPPED' and row.get('skipReason') == 'AGGREGATION_NOT_COMPLETED'
                    and row.get('stepStatus') == 'COMPLETED'):
                skipped += 1
            elif state != 'COMPLETE' or row.get('stepStatus') != 'COMPLETED':
                row_incomplete = True
            for key, label in labels.items():
                if key not in metrics:
                    unmeasured.add(label)
                elif type(metrics[key]) is not int or metrics[key] < 0:
                    row_incomplete = True
                else:
                    totals[label] = totals.get(label, 0) + metrics[key]
            incomplete += row_incomplete
    detail = ' / '.join(f'{label} {value:,}건' for label, value in totals.items())
    lines = [f'  {prefix}: {detail}'] if detail else []
    if missing:
        lines.append(f'  {prefix}: 미집계 {missing}개 실행·Step (과거 실행 포함)')
    if unmeasured:
        lines.append('  미집계 지표: ' + ', '.join(sorted(unmeasured)) + ' (표시 건수는 확인된 커밋분)')
    if incomplete:
        lines.append(f'  처리량 기록 불완전 {incomplete}개 Step: 표시 건수는 확인된 커밋분')
    if skipped:
        lines.append(f'  작업 생략 {skipped}회: 선행 집계 완료 기록 없음')
    return lines, bool(missing or unmeasured or incomplete or skipped)


def summarize(data, now, batch_zone, *, metadata_zone=None):
    """수집 실패·비활성·실행 중·미실행·실패를 구분한 메일 본문. 원본 오류는 포함하지 않음."""
    start, end = (parse_time(data[key], UTC) for key in ('start', 'end'))
    lines = ['메추리 매일 운영 요약', f'보고 구간: {start.astimezone(KST):%Y-%m-%d %H:%M} ~ {end.astimezone(KST):%Y-%m-%d %H:%M} (한국시간)',
             f'조회 시각: {now.astimezone(KST):%Y-%m-%d %H:%M:%S} (한국시간)',
             f'배치 예약 시간대: {batch_zone} | 실행 이력 시간대: {metadata_zone or batch_zone}', '', '[서비스]']
    issues = len(data['errors'])
    for name, state in data['services'].items():
        lines.append(f'- {name}: {state}')
        issues += state != '정상'
    backend = data.get('backendErrors', {})
    count = backend.get('count')
    lines += ['', '[백엔드 오류 로그]',
              f'- 구간 내 ERROR/FATAL: {count}건 (수집 범위 내)' if count is not None else '- 오류 로그: 확인 불가']
    if backend.get('truncated'):
        lines.append('- 수집 크기 한도 초과: 표시 건수는 전체 오류 건수의 하한이며 서버 로그 확인 필요')
    if backend.get('coverage') in ('unverified', 'incomplete', 'unavailable'):
        lines.append('- 전체 구간 로그 보존: 확인 불가. 수집 범위의 0건은 하루 전체 오류 없음을 보장하지 않음')
    lines.extend('- ' + error for error in backend.get('errors', []))
    issues += (count is None or count > 0 or bool(backend.get('truncated')) or bool(backend.get('errors'))
               or backend.get('coverage') in ('incomplete', 'unavailable'))
    lines += ['', '[배치 실행 결과]']
    rows = data['jobs']
    for name, label, _, _, _ in JOBS:
        settings = (data['settings'] or {}).get(name)
        executions = [r for r in rows or [] if r.get('name') == name]
        try:
            for row in executions:
                row['_created'] = parse_time(row['createdAt'], metadata_zone or batch_zone)
                row['_start'] = parse_time(row['startedAt'], metadata_zone or batch_zone)
                row['_end'] = parse_time(row['endedAt'], metadata_zone or batch_zone)
                if row['_created'] is None or any(t and t > now + timedelta(minutes=1)
                                                 for t in (row['_created'], row['_start'], row['_end'])):
                    raise ValueError('실행 이력 시간대 확인 필요')
            latest = max(executions, key=lambda r: r['id']) if executions else None
            completed = [r for r in executions if r['status'] == 'COMPLETED' and r['_end']]
            success = max((r['_end'] for r in completed), default=None)
            period_rows = [r for r in executions if start <= (r['_end'] or r['_created']) < end]
            failures = sum(r['status'] in ('FAILED', 'STOPPED', 'ABANDONED', 'UNKNOWN') for r in period_rows)
            if rows is None or settings is None:
                status = '확인 불가'
            elif not settings['enabled']:
                status = '비활성'
            elif latest and latest['status'] in ('STARTING', 'STARTED', 'STOPPING'):
                status = '실행 중'
            elif latest is None or latest['_created'] < last_due(
                    settings['cron'], now, batch_zone):
                status = '예정 시각 이후 미실행'
            elif latest['status'] != 'COMPLETED' or failures:
                status = '실패·중단 이력 확인 필요'
            else:
                status = '정상 완료'
            issues += status not in ('정상 완료', '비활성')
            last = f'{success.astimezone(KST):%m-%d %H:%M} KST' if success else '없음·확인 불가'
            started = (f'{latest["_start"].astimezone(KST):%Y-%m-%d %H:%M:%S} KST'
                       if latest and latest['_start'] else '없음·확인 불가')
            lines += [f'- {label}: {status}', f'  최근 실행 시작: {started}',
                      f'  최근 성공: {last} | 구간 내 실패·중단: {failures}회']
            processing_lines, processing_issue = processing_summary(
                [r for r in completed if start <= r['_end'] < end], data.get('processingResults'))
            lines.extend(processing_lines)
            issues += processing_issue
            failed = [r for r in period_rows if r['status'] in FAILED_STATUSES and r['_end']]
            if failed:
                partial_lines, partial_issue = processing_summary(failed, data.get('processingResults'), partial=True)
                lines.extend(partial_lines)
                issues += partial_issue
        except (ValueError, TypeError, KeyError, ReportError):
            issues += 1
            lines.append(f'- {label}: 실행 이력 또는 일정 확인 불가')
    lines += ['', '[처리량·대기]']
    try:
        counts = data['counts']
        if counts is None or any(type(counts[key]) is not int or counts[key] < 0 for key in ('videos', 'foods', 'applePending', 'appleExhausted')):
            raise ValueError()
        lines += [f'- 구간 내 마지막 수집 시각이 갱신된 영상 연결 {counts["videos"]}건 / 음식 {counts["foods"]}개',
                  f'- Apple 철회 대기 {counts["applePending"]}건 / 재시도 소진 {counts["appleExhausted"]}건']
        issues += counts['appleExhausted'] > 0
    except (ValueError, TypeError, KeyError):
        issues += 1
        lines.append('- 처리량·대기 건수: 확인 불가')
    if data['backlog']:
        lines.append('- 보존 적체: ' + ', '.join(f'{key} {value}건' for key, value in sorted(data['backlog'].items())))
        issues += any(data['backlog'].values())
    else:
        issues += 1
        lines.append('- 보존 적체: 확인 불가')
    lines += ['', '[해석 기준]', '- 처리량은 구간 안에 종료된 실행 기준입니다. 실패·중단 실행의 커밋분은 완료 합계와 분리합니다.',
              '- 실행별 처리량은 재실행의 반복 처리를 포함합니다. 미집계·기록 불완전은 처리량 0을 뜻하지 않습니다.',
              '- 조회 작업은 실행 한도 내 선택 건수이며 전체 대기량과 다릅니다. Apple 성공은 외부 성공 응답 후 DB 커밋 기준입니다.',
              '- 영상은 음식-영상 연결 행 기준이며 반복 갱신을 한 번으로 계산합니다.',
              '- 적체 gauge는 현재 프로세스의 최근 측정값이며 재시작 시 초기화될 수 있습니다. 카운터를 24시간 처리량으로 사용하지 않습니다.',
              '- 배치 일정 판정에는 10분의 유예를 적용합니다. 실행 중은 성공으로 간주하지 않습니다.']
    if data['errors']:
        lines += ['', '[조회 오류]', *('- ' + item for item in data['errors'])]
    subject = f'[메추리 운영 요약][{"확인 필요" if issues else "정상"}] {end.astimezone(KST):%Y-%m-%d}'
    return subject, '\n'.join(lines) + '\n'


def email_address(value):
    if not re.fullmatch(r'[A-Za-z0-9._+%\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}', value or ''):
        raise ReportError('메일 주소는 표시 이름 없이 단일 주소로 설정 필요')
    return value


@contextmanager
def locked(directory):
    directory.mkdir(parents=True, exist_ok=True, mode=0o700)
    with (directory / 'report.lock').open('a') as stream:
        try:
            fcntl.flock(stream, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise ReportError('다른 보고서 생성·발송이 실행 중') from None
        try:
            yield
        finally:
            fcntl.flock(stream, fcntl.LOCK_UN)


def save_state(path, value):
    temporary = path.with_suffix('.tmp')
    with open(temporary, 'w', encoding='utf-8', opener=lambda p, flags: os.open(p, flags, 0o600)) as stream:
        json.dump(value, stream, ensure_ascii=False)
    temporary.replace(path)


def send_report(subject, body, start, end, directory, sender, recipient, region, *, retry_uncertain=False, attachment=None,
                attachment_name='batch-failures.json'):
    """일별 잠금·발송 기록으로 중복 방지. 응답 유실 후에는 명시적 재시도만 허용."""
    sender, recipient = email_address(sender), email_address(recipient)
    if not re.fullmatch(r'[a-z]{2}(?:-[a-z]+)+-\d+', region or ''):
        raise ReportError('SES 리전 설정 확인 필요')
    with locked(directory):
        state_path = directory / f'{end.astimezone(KST):%Y-%m-%d}.json'
        state = json.loads(state_path.read_text()) if state_path.exists() else {}
        if state_path.exists() and (not isinstance(state, dict) or state.get('status') not in ('sent', 'sending', 'uncertain')
                                    or state.get('end') != end.isoformat()):
            raise ReportError('발송 기록이 올바르지 않음: 접수 여부와 기록을 확인하세요.')
        if state.get('status') == 'sent':
            return 'already-sent'
        if state.get('status') in ('sending', 'uncertain') and not retry_uncertain:
            raise ReportError('이전 메일 접수 여부 불명: SES 확인 후 --retry-uncertain으로만 재시도 가능')
        request = {'FromEmailAddress': sender, 'Destination': {'ToAddresses': [recipient]},
                   'Content': {'Simple': {'Subject': {'Data': subject, 'Charset': 'UTF-8'},
                                          'Body': {'Text': {'Data': body, 'Charset': 'UTF-8'}}}}}
        if attachment is not None:
            message = EmailMessage(policy=SMTP)
            message['From'], message['To'], message['Subject'] = sender, recipient, subject
            message.set_content(body)
            message.add_attachment(json.dumps(attachment, ensure_ascii=False, indent=2).encode('utf-8'),
                                   maintype='application', subtype='json', filename=attachment_name)
            raw = message.as_bytes()
            if len(raw) > 8_000_000:
                raise ReportError('진단 첨부 크기 초과: 서버에서 실행 이력을 확인하세요.')
            request['Content'] = {'Raw': {'Data': base64.b64encode(raw).decode('ascii')}}
        state = {'status': 'sending', 'start': start.isoformat(), 'end': end.isoformat()}
        save_state(state_path, state)
        try:
            with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', dir=directory,
                                             prefix='.ses-', suffix='.json') as payload:
                json.dump(request, payload, ensure_ascii=False)
                payload.flush()
                output = run(['aws', 'sesv2', 'send-email', '--region', region, '--cli-input-json',
                              'file://' + payload.name, '--cli-binary-format', 'base64', '--no-cli-pager'], timeout=45,
                             env=dict(os.environ, AWS_MAX_ATTEMPTS='1', AWS_RETRY_MODE='standard',
                                      AWS_CLI_AUTO_PROMPT='off'))
            receipt = json.loads(output)
            if not isinstance(receipt.get('MessageId'), str) or not receipt['MessageId']:
                raise ValueError()
        except (ReportError, ValueError, AttributeError) as error:
            state['status'] = 'uncertain'
            code = error.code if isinstance(error, ReportError) and error.code in SES_ERROR_CODES else None
            if code:
                state['errorCode'] = code
            save_state(state_path, state)
            reason = str(error) if code else '주소 인증·IAM 권한·SES 상태 확인 필요'
            raise ReportError('SES 발송 접수 실패 또는 응답 불명: ' + reason, code=code) from None
        state.update(status='sent', messageId=receipt['MessageId'])
        save_state(state_path, state)
        return 'sent'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--send', action='store_true', help='SES 실제 발송. 생략하면 보고서 미리보기')
    parser.add_argument('--retry-uncertain', action='store_true', help='SES 접수 여부 확인 후에만 사용')
    parser.add_argument('--now', help='시간대가 포함된 보고 기준 시각. 미리보기·검증 전용')
    parser.add_argument('--state-directory', type=Path, default=Path('/var/lib/recommend-food-operations-report'))
    args = parser.parse_args()
    try:
        now = datetime.fromisoformat(args.now) if args.now else datetime.now(UTC)
        if now.tzinfo is None or args.now and args.send:
            raise ReportError('--now는 시간대를 포함한 미리보기에서만 사용 가능')
        zone = KST
        # 이전 환경 파일의 값은 메타데이터 해석 fallback에만 사용
        metadata_zone = ZoneInfo(os.environ.get('OPS_REPORT_METADATA_TIME_ZONE',
                                                os.environ.get('OPS_REPORT_BATCH_TIME_ZONE', 'UTC')))
        data = collect(now, zone, os.environ.get('OPS_REPORT_APP_PROJECT', 'recommend-food-app'),
                       os.environ.get('OPS_REPORT_INFRA_PROJECT', 'recommend-food-infra'), metadata_zone=metadata_zone)
        subject, body = summarize(data, now, zone, metadata_zone=metadata_zone)
        diagnostics = collect_failures(data, now, metadata_zone,
                                       os.environ.get('OPS_REPORT_APP_PROJECT', 'recommend-food-app'),
                                       os.environ.get('OPS_REPORT_INFRA_PROJECT', 'recommend-food-infra'))
        backend = data.get('backendErrors', {})
        backend_diagnostics = backend if backend.get('count', 0) and backend['count'] > 0 else None
        if args.send:
            start, end = period(now)
            result = send_report(subject, body, start, end, args.state_directory,
                                 os.environ.get('OPS_REPORT_FROM_EMAIL'), os.environ.get('OPS_REPORT_TO_EMAIL'),
                                 os.environ.get('AWS_REGION', 'ap-northeast-2'), retry_uncertain=args.retry_uncertain)
            print('운영 요약: ' + result)
            failures = []
            for label, folder, attachment, filename, description in (
                    ('배치 실패 진단', 'diagnostics', diagnostics, 'batch-failures.json',
                     '비정상 종료 배치의 실행 정보·Step EXIT_MESSAGE·최초 예외 후보를 첨부합니다.'),
                    ('백엔드 오류 진단', 'backend-diagnostics', backend_diagnostics, 'backend-errors.json',
                     '보고 구간 내 Backend ERROR/FATAL 로그의 건수·발생 시각·예외 스택 표본을 첨부합니다.')):
                if attachment is None:
                    continue
                try:
                    result = send_report(f'[메추리 {label}] {end.astimezone(KST):%Y-%m-%d}',
                                         description + '\n민감한 메시지 값은 생략했으며 수집 범위는 첨부에서 확인하세요.\n',
                                         start, end, args.state_directory / folder,
                                         os.environ.get('OPS_REPORT_FROM_EMAIL'), os.environ.get('OPS_REPORT_TO_EMAIL'),
                                         os.environ.get('AWS_REGION', 'ap-northeast-2'),
                                         retry_uncertain=args.retry_uncertain, attachment=attachment,
                                         attachment_name=filename)
                    print(label + ': ' + result)
                except ReportError as error:
                    failures.append(label + ': ' + str(error))
            if failures:
                raise ReportError('; '.join(failures))
        else:
            print(subject + '\n\n' + body)
            if diagnostics:
                print('[별도 진단 메일 첨부 미리보기]\n' + json.dumps(diagnostics, ensure_ascii=False, indent=2))
            if backend_diagnostics:
                print('[백엔드 오류 진단 메일 첨부 미리보기]\n' + json.dumps(backend_diagnostics, ensure_ascii=False, indent=2))
    except ReportError as error:
        print('운영 요약 실패: ' + str(error), file=sys.stderr)
        return 1
    except (ValueError, KeyError, OSError):
        print('운영 요약 실패: 설정·발송 기록·서비스 접근 권한을 확인하세요.', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
