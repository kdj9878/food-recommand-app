"""일일 운영 요약의 시간 경계·조회 실패·메일 중복·설치 보존 계약."""
from contextlib import redirect_stdout, redirect_stderr
from datetime import datetime, timedelta, timezone
from email import policy
from email.parser import BytesParser
import importlib.util
import io
import json
import os
from pathlib import Path
import base64
import shlex
import shutil
import stat
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]


def load(name, filename):
    spec = importlib.util.spec_from_file_location(name, ROOT / 'deploy' / filename)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


report = load('daily_operations_report', 'daily-operations-report.py')
installer = load('install_operations_report', 'install-operations-report.py')
NOW = datetime(2026, 11, 28, 0, 5, tzinfo=timezone.utc)
UTC = timezone.utc


def sample():
    start, end = report.period(NOW)
    return {'start': start.isoformat(), 'end': end.isoformat(), 'errors': [],
            'backendErrors': {'count': 0, 'truncated': False, 'errors': [], 'samples': []},
            'services': {'backend': '정상', 'batch': '정상', 'mysql': '정상'},
            'settings': {name: {'enabled': index == 0, 'cron': cron} for index, (name, _, _, cron, _) in enumerate(report.JOBS)},
            'jobs': [{'name': report.JOBS[0][0], 'id': 1, 'status': 'COMPLETED',
                      'createdAt': '2026-11-27T03:00:00', 'startedAt': '2026-11-27T03:00:01',
                      'endedAt': '2026-11-27T03:10:00', 'read': 10, 'write': 8, 'skip': 2, 'rollback': 0}],
            'processingResults': [{'executionId': 1, 'stepId': 1, 'stepName': 'mukbangVideoCollectionStep',
                                   'stepStatus': 'COMPLETED', 'recordingStatus': 'COMPLETE',
                                   'metrics': {'selectedFoods': 30, 'processedFoods': 30, 'upsertedVideos': 3273},
                                   'skipReason': None}],
            'counts': {'videos': 6, 'foods': 2, 'applePending': 0, 'appleExhausted': 0},
            'backlog': {'food_search_session': 0}}


class TimeAndSummaryTest(unittest.TestCase):
    def test_korean_nine_am_boundary_and_previous_day(self):
        start, end = report.period(NOW)
        self.assertEqual(end, datetime(2026, 11, 28, tzinfo=UTC))
        self.assertEqual(end - start, timedelta(days=1))
        self.assertEqual(report.period(end), (start, end))
        self.assertEqual(report.period(end - timedelta(microseconds=1))[1], start)
        self.assertEqual(report.parse_time('2026-11-28T09:00:00', report.KST), end)
        self.assertEqual(report.parse_time('2026-11-28T09:00:00+09:00', UTC), end)
        self.assertIsNone(report.parse_time(None, UTC))

    def test_daily_and_frequent_schedules_respect_grace_and_explicit_zone(self):
        now = datetime(2026, 11, 28, 3, 5, tzinfo=UTC)
        self.assertEqual(report.last_due('0 0 3 * * *', now, UTC), datetime(2026, 11, 27, 3, tzinfo=UTC))
        self.assertEqual(report.last_due('0 0 3 * * *', now + timedelta(minutes=6), UTC), datetime(2026, 11, 28, 3, tzinfo=UTC))
        self.assertEqual(report.last_due('0 * * * * *', NOW, UTC), NOW - timedelta(minutes=10))
        self.assertEqual(report.last_due('0 */5 * * * *', NOW + timedelta(minutes=3), UTC).minute, 55)
        self.assertEqual(report.last_due('0 0 3 * * *', NOW, report.KST), datetime(2026, 11, 27, 18, tzinfo=UTC))
        for cron in ['bad', '0 0 25 * * *', '1 * * * * *', '0 0 * * * *', '0 0 3 * * MON', '0 */0 * * * *']:
            with self.subTest(cron=cron), self.assertRaises(report.ReportError):
                report.last_due(cron, NOW, UTC)

    def test_healthy_summary_keeps_disabled_jobs_and_labels_counts(self):
        subject, body = report.summarize(sample(), NOW, UTC)
        self.assertIn('[정상]', subject)
        self.assertIn('먹방 영상 수집: 정상 완료', body)
        self.assertIn('최근 실행 시작: 2026-11-27 12:00:01 KST', body)
        self.assertIn('비활성', body)
        self.assertIn('영상 연결 upsert 3,273건', body)
        self.assertIn('영상 연결 6건 / 음식 2개', body)
        self.assertIn('재시작 시 초기화', body)

    def test_latest_execution_start_is_shown_for_completed_failed_running_and_disabled_jobs(self):
        for status, enabled in (('COMPLETED', True), ('FAILED', True), ('STARTED', True), ('COMPLETED', False)):
            with self.subTest(status=status, enabled=enabled):
                data = sample()
                data['settings'][report.JOBS[0][0]]['enabled'] = enabled
                data['jobs'].insert(0, dict(data['jobs'][0], id=2, status=status,
                                            startedAt='2026-11-27T04:00:02',
                                            endedAt=None if status == 'STARTED' else '2026-11-27T04:10:00'))
                _, body = report.summarize(data, NOW, UTC)
                self.assertIn('최근 실행 시작: 2026-11-27 13:00:02 KST', body)
                self.assertNotIn('최근 실행 시작: 2026-11-27 12:00:01 KST', body)

    def test_missing_start_or_execution_is_not_replaced_by_creation_or_previous_start(self):
        for mode in ('null_start', 'no_executions', 'unavailable'):
            with self.subTest(mode=mode):
                data = sample()
                if mode == 'null_start':
                    data['jobs'].append(dict(data['jobs'][0], id=2, status='STARTING',
                                             startedAt=None, endedAt=None))
                else:
                    data['jobs'] = [] if mode == 'no_executions' else None
                _, body = report.summarize(data, NOW, UTC)
                self.assertIn('최근 실행 시작: 없음·확인 불가', body.split('최근 성공:', 1)[0])
                self.assertNotIn('최근 실행 시작: 2026-', body)

    def test_malformed_start_is_reported_as_unreadable(self):
        data = sample()
        data['jobs'][0]['startedAt'] = 'invalid'
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('확인 필요', subject)
        self.assertIn('먹방 영상 수집: 실행 이력 또는 일정 확인 불가', body)

    def test_failed_then_successful_execution_still_reports_failure(self):
        data = sample()
        failed = dict(data['jobs'][0], id=0, status='FAILED', endedAt='2026-11-27T02:00:00')
        data['jobs'].append(failed)
        subject, body = report.summarize(data, NOW, UTC)
        self.assertIn('확인 필요', subject)
        self.assertIn('실패·중단 이력 확인 필요', body)
        self.assertIn('실패·중단: 1회', body)
        self.assertIn('영상 연결 upsert 3,273건', body)

    def test_missing_running_unknown_and_unreadable_data_are_not_healthy(self):
        for mode in ('missing', 'running', 'unsupported', 'missing_settings', 'missing_db', 'malformed'):
            data = sample()
            if mode == 'missing': data['jobs'] = []
            elif mode == 'running': data['jobs'][0].update(status='STARTED', endedAt=None)
            elif mode == 'unsupported': data['settings'][report.JOBS[0][0]]['cron'] = '0 0 0 * * MON'
            elif mode == 'missing_settings': data['settings'] = None
            elif mode == 'missing_db': data['jobs'] = None
            else: data['jobs'][0]['endedAt'] = 'invalid'
            with self.subTest(mode=mode):
                subject, body = report.summarize(data, NOW, UTC)
                self.assertIn('확인 필요', subject)
                self.assertNotIn('먹방 영상 수집: 정상 완료', body)

    def test_window_uses_exclusive_end_and_only_completed_step_counts(self):
        data = sample()
        boundary = dict(data['jobs'][0], id=2, read=999, write=999, endedAt=data['end'])
        data['jobs'].append(boundary)
        _, body = report.summarize(data, NOW, UTC)
        self.assertIn('영상 연결 upsert 3,273건', body)
        self.assertNotIn('1007', body)

    def test_backlog_exhausted_and_invalid_count_data_need_attention(self):
        for values in ({'appleExhausted': 1}, {'videos': -1}, {'videos': '6'}):
            data = sample(); data['counts'].update(values)
            with self.subTest(values=values):
                self.assertIn('확인 필요', report.summarize(data, NOW, UTC)[0])
        data = sample(); data['counts'] = None; data['backlog'] = None; data['errors'] = ['조회 실패']
        self.assertIn('확인 불가', report.summarize(data, NOW, UTC)[1])
        data = sample(); data['backlog']['food_search_session'] = 100
        self.assertIn('확인 필요', report.summarize(data, NOW, UTC)[0])
        data = sample(); data['backlog'] = None
        self.assertIn('확인 필요', report.summarize(data, NOW, UTC)[0])

    def test_apple_scheduler_uses_korean_time_like_other_jobs(self):
        data = sample()
        name = 'appleTokenRevocationJob'
        data['settings'] = {key: dict(value, enabled=key == name) for key, value in data['settings'].items()}
        data['settings'][name]['cron'] = '0 0 3 * * *'
        data['jobs'] = [dict(data['jobs'][0], name=name, createdAt='2026-11-28T03:00:00',
                             startedAt='2026-11-28T03:00:00', endedAt='2026-11-28T03:01:00')]
        _, body = report.summarize(data, NOW, report.KST)
        self.assertIn('Apple 토큰 철회: 정상 완료', body)

    def test_daily_jobs_are_complete_at_nine_am_kst_with_independent_metadata_zone(self):
        for metadata_zone in (UTC, report.KST):
            data = sample()
            data['jobs'] = []
            data['processingResults'] = []
            for index, (name, label, _, cron, _) in enumerate(report.JOBS[:8]):
                data['settings'][name]['enabled'] = True
                fields = cron.split()
                started = datetime(2026, 11, 28, int(fields[2]), int(fields[1]), tzinfo=report.KST)
                encode = lambda value: value.astimezone(metadata_zone).replace(tzinfo=None).isoformat()
                data['jobs'].append({'name':name, 'id':index+1, 'status':'COMPLETED',
                                     'createdAt':encode(started), 'startedAt':encode(started),
                                     'endedAt':encode(started+timedelta(minutes=1)),
                                     'read':1, 'write':1, 'skip':0, 'rollback':0})
                step_name = name.removesuffix('Job') + 'Step'
                data['processingResults'].append({
                    'executionId': index + 1, 'stepId': index + 1, 'stepName': step_name,
                    'stepStatus': 'COMPLETED', 'recordingStatus': 'COMPLETE',
                    'metrics': {key: 0 for key in report.PROCESSING_METRICS[step_name]}})
            subject, body = report.summarize(data, NOW, report.KST, metadata_zone=metadata_zone)
            self.assertIn('[정상]', subject)
            for _, label, *_ in report.JOBS[:8]:
                self.assertIn(label + ': 정상 완료', body)

    def test_preference_missing_execution_is_detected_after_korean_five_am_grace(self):
        data = sample()
        name = 'foodSearchPreferenceAggregationJob'
        data['settings'] = {key:dict(value, enabled=key==name) for key,value in data['settings'].items()}
        data['jobs'] = [dict(data['jobs'][0], name=name, createdAt='2026-11-29T05:00:00',
                             startedAt='2026-11-29T05:00:00', endedAt='2026-11-29T05:01:00')]
        before = datetime(2026, 11, 30, 5, 9, 59, tzinfo=report.KST)
        after = before + timedelta(seconds=1)
        data['start'], data['end'] = (value.isoformat() for value in report.period(before))
        self.assertIn('검색 선호도 집계: 정상 완료', report.summarize(
            data, before, report.KST, metadata_zone=report.KST)[1])
        self.assertIn('검색 선호도 집계: 예정 시각 이후 미실행', report.summarize(
            data, after, report.KST, metadata_zone=report.KST)[1])

    def test_metadata_zone_is_independent_from_schedule_and_future_rows_are_unknown(self):
        data = sample()
        for key in ('createdAt', 'startedAt', 'endedAt'):
            data['jobs'][0][key] = (datetime.fromisoformat(data['jobs'][0][key]) + timedelta(hours=9)).isoformat()
        subject, body = report.summarize(data, NOW, UTC, metadata_zone=report.KST)
        self.assertIn('[정상]', subject)
        self.assertIn('최근 성공: 11-27 12:10 KST', body)
        self.assertIn('최근 실행 시작: 2026-11-27 12:00:01 KST', body)
        self.assertIn('영상 연결 upsert 3,273건', body)
        self.assertIn("CREATE_TIME >= '2026-11-27 09:00:00'", report.metadata_sql(report.period(NOW)[0], report.KST))
        for key in ('createdAt', 'startedAt', 'endedAt'):
            invalid = sample()
            invalid['jobs'][0][key] = (NOW + timedelta(hours=9)).isoformat()
            with self.subTest(key=key):
                subject, body = report.summarize(invalid, NOW, UTC)
                self.assertIn('확인 필요', subject)
                self.assertIn('실행 이력 또는 일정 확인 불가', body)


class CollectionTest(unittest.TestCase):
    def test_ses_errors_expose_only_allowlisted_code_and_raw_permission_hint(self):
        for code in ('AccessDenied', 'AccessDeniedException', 'MessageRejected'):
            stderr = f'An error occurred ({code}) when calling the SendEmail operation: synthetic-private-identity ses:SendRawEmail'
            with patch.object(report.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', stderr)), \
                 self.assertRaises(report.ReportError) as raised:
                report.run(['aws', 'sesv2', 'send-email'])
            self.assertEqual(raised.exception.code, code)
            self.assertNotIn('synthetic-private-identity', str(raised.exception))
            self.assertEqual('ses:SendRawEmail' in str(raised.exception), code.startswith('AccessDenied'))
        for arguments, stderr in [(['aws','sesv2','send-email'], 'An error occurred (SyntheticPrivateError) synthetic-secret'),
                                  (['docker','exec'], 'An error occurred (AccessDeniedException) synthetic-secret')]:
            with patch.object(report.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', stderr)), \
                 self.assertRaises(report.ReportError) as raised:
                report.run(arguments)
            self.assertIsNone(raised.exception.code)
            self.assertNotIn('synthetic', str(raised.exception))

    def test_command_errors_do_not_expose_credentials_or_stderr(self):
        with patch.object(report.subprocess, 'run', return_value=subprocess.CompletedProcess([], 0, 'synthetic-output', '')):
            self.assertEqual(report.run(['synthetic-command']), 'synthetic-output')
        failures = [OSError('synthetic-token'), subprocess.TimeoutExpired('synthetic-token', 1)]
        for failure in failures:
            with patch.object(report.subprocess, 'run', side_effect=failure), self.assertRaises(report.ReportError) as raised:
                report.run(['synthetic-command'])
            self.assertNotIn('synthetic-token', str(raised.exception))
        with patch.object(report.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', 'synthetic-token')), self.assertRaises(report.ReportError) as raised:
            report.run(['synthetic-command'])
        self.assertNotIn('synthetic-token', str(raised.exception))

    def test_container_identity_requires_one_project_service_match(self):
        for output in ('', 'not-an-id', 'a'*12 + '\n' + 'b'*12):
            with patch.object(report, 'run', return_value=output), self.assertRaises(report.ReportError):
                report.container('synthetic-project', 'batch')
        with patch.object(report, 'run', return_value='a'*12) as command:
            self.assertEqual(report.container('synthetic-project', 'batch'), 'a'*12)
            self.assertIn('label=com.docker.compose.project=synthetic-project', command.call_args.args[0])

    def test_query_uses_stdin_and_only_json_objects(self):
        with patch.object(report, 'run', return_value='{"kind":"counts"}\n') as command:
            self.assertEqual(report.query('synthetic-container', 'SELECT 1;'), [{'kind':'counts'}])
            self.assertEqual(command.call_args.kwargs['input'], 'SELECT 1;')
            self.assertNotIn('SELECT 1;', str(command.call_args.args))
        for output in ('not-json', '[]', '1'):
            with patch.object(report, 'run', return_value=output), self.assertRaises(report.ReportError):
                report.query('synthetic-container', 'SELECT 1;')
        with patch.object(report, 'METADATA_LIMIT', 1), patch.object(report, 'run', return_value='{}\n{}'), self.assertRaises(report.ReportError):
            report.query('synthetic-container', 'SELECT 1;')

    def test_settings_only_reads_allowlisted_nonsecret_flags(self):
        values = '\n'.join(value for _, _, _, cron, enabled in report.JOBS for value in (str(enabled).lower(), cron)) + '\n'
        with patch.object(report, 'run', return_value=values) as command:
            settings = report.job_settings('synthetic-container')
            self.assertFalse(settings['appleCredentialReencryptionJob']['enabled'])
            self.assertNotIn('PASSWORD', str(command.call_args))
            self.assertNotIn('PRIVATE_KEY', str(command.call_args))
        for value in ('', values.replace('true', 'invalid', 1)):
            with patch.object(report, 'run', return_value=value), self.assertRaises(report.ReportError):
                report.job_settings('synthetic-container')

    def test_backlog_handles_labels_zero_and_invalid_metrics(self):
        prefix = report.BACKLOG_METRIC
        with patch.object(report, 'run', return_value=f'{prefix}{{application="batch",data_type="food_search_session"}} 3.0\nother_total 100'):
            self.assertEqual(report.backlog('synthetic-container'), {'food_search_session':3})
        for value in ('NaN', '-1', '1.5', 'invalid'):
            with patch.object(report, 'run', return_value=f'{prefix}{{data_type="food_search_session"}} {value}'), self.assertRaises(report.ReportError):
                report.backlog('synthetic-container')
        with patch.object(report, 'run', return_value='other_total 100'), self.assertRaises(report.ReportError):
            report.backlog('synthetic-container')

    def test_health_and_partial_collection_preserve_unknowns(self):
        for response, expected in [({'running':True,'health':'healthy'},'정상'), ({'running':True,'health':None},'실행 중·health 확인 불가'), ({'running':False,'health':None},'비정상')]:
            with patch.object(report, 'run', return_value=json.dumps(response)):
                self.assertEqual(report.health('synthetic-container'), expected)
        for value in ('bad-json', '{}', '{"running":"true"}'):
            with patch.object(report, 'run', return_value=value), self.assertRaises(report.ReportError):
                report.health('synthetic-container')
        with patch.object(report, 'container', side_effect=report.ReportError('hidden')):
            data = report.collect(NOW, UTC, 'app', 'infra')
        self.assertEqual(len(data['errors']), 3)
        self.assertIsNone(data['jobs'])
        self.assertNotIn('hidden', json.dumps(data))
        with patch.object(report, 'container', return_value='a'*12), patch.object(report, 'health', return_value='정상'), \
             patch.object(report, 'collect_backend_errors', return_value=sample()['backendErrors']), \
             patch.object(report, 'job_settings', side_effect=report.ReportError('hidden')), patch.object(report, 'backlog', side_effect=report.ReportError('hidden')), \
             patch.object(report, 'query', side_effect=[report.ReportError('hidden'), [], report.ReportError('hidden')]):
            data = report.collect(NOW, UTC, 'app', 'infra')
        self.assertEqual(len(data['errors']), 5)

    def test_successful_collection_calls_read_only_queries(self):
        with patch.object(report, 'container', return_value='a'*12), patch.object(report, 'health', return_value='정상'), \
             patch.object(report, 'collect_backend_errors', return_value=sample()['backendErrors']), \
             patch.object(report, 'job_settings', return_value={}), patch.object(report, 'backlog', return_value={}), \
             patch.object(report, 'query', side_effect=[sample()['jobs'], [sample()['counts']], sample()['processingResults']]) as queries:
            data = report.collect(NOW, UTC, 'app', 'infra')
        self.assertEqual(data['errors'], [])
        self.assertEqual(data['counts']['videos'], 6)
        for call in queries.call_args_list:
            self.assertIn('SET TRANSACTION READ ONLY', call.args[1])
            self.assertIn('ROLLBACK', call.args[1])


class LogStreamingTest(unittest.TestCase):
    def command(self, code):
        return [sys.executable, '-c', code]

    def test_stream_preserves_utf8_separators_merges_stderr_and_keeps_final_line(self):
        code = "import os; os.write(1, '첫째\\u2028본문\\n'.encode()); os.write(2, '둘째'.encode())"
        self.assertEqual(list(report.stream_log_lines(self.command(code))), ['첫째\u2028본문', '둘째'])
        self.assertEqual(list(report.stream_log_lines(self.command('pass'))), [])
        code = "import os; os.write(1, ('가' * 30000 + '\\n끝').encode())"
        self.assertEqual(list(report.stream_log_lines(self.command(code))), ['가' * 30000, '끝'])

    def test_byte_limit_keeps_delivered_lines_and_accepts_exact_limit(self):
        for payload, fails in [(b'ok\n', False), (b'ok\nx', True)]:
            with self.subTest(payload=payload), patch.object(report, 'BACKEND_LOG_BYTE_LIMIT', 3):
                stream = report.stream_log_lines(self.command(f'import os; os.write(1, {payload!r})'))
                self.assertEqual(next(stream), 'ok')
                if fails:
                    with self.assertRaises(report.ReportError) as raised:
                        list(stream)
                    self.assertEqual(raised.exception.code, 'LogLimitExceeded')
                else:
                    self.assertEqual(list(stream), [])

    def test_line_limit_checks_complete_and_pending_rows(self):
        for payload, fails in [(b'abc', False), (b'abc\n', False), (b'abcd', True), (b'abcd\n', True)]:
            with self.subTest(payload=payload), patch.object(report, 'BACKEND_LOG_LINE_LIMIT', 3):
                stream = report.stream_log_lines(self.command(f'import os; os.write(1, {payload!r})'))
                if fails:
                    with self.assertRaises(report.ReportError) as raised:
                        list(stream)
                    self.assertEqual(raised.exception.code, 'LogLimitExceeded')
                else:
                    self.assertEqual(list(stream), ['abc'])

    def test_failures_are_redacted_and_partial_output_survives_nonzero_exit(self):
        stream = report.stream_log_lines(self.command("import os; os.write(1, b'ok\\n'); raise SystemExit(1)"))
        self.assertEqual(next(stream), 'ok')
        with self.assertRaisesRegex(report.ReportError, '명령 실패'):
            list(stream)
        with patch.object(report.subprocess, 'Popen', side_effect=OSError('synthetic-private')):
            with self.assertRaises(report.ReportError) as raised:
                list(report.stream_log_lines(['synthetic-private']))
        self.assertNotIn('synthetic-private', str(raised.exception))
        with self.assertRaises(report.ReportError):
            list(report.stream_log_lines(self.command("import os; os.write(1, b'\\xff')")))

    def test_timeout_covers_silent_child_expired_deadline_and_eof_before_exit(self):
        for code, timeout in [('import time; time.sleep(30)', 0),
                              ('import time; time.sleep(30)', 0.2),
                              ('import os, time; os.close(1); os.close(2); time.sleep(30)', 0.2)]:
            with self.subTest(code=code, timeout=timeout), self.assertRaises(report.ReportError):
                list(report.stream_log_lines(self.command(code), timeout=timeout))

    def test_consumer_close_kills_child_and_closes_pipe(self):
        process = subprocess.Popen(self.command("import time; print('ok', flush=True); time.sleep(30)"),
                                   stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        with patch.object(report.subprocess, 'Popen', return_value=process):
            stream = report.stream_log_lines(['synthetic-command'])
            self.assertEqual(next(stream), 'ok')
            stream.close()
        self.assertIsNotNone(process.poll())
        self.assertTrue(process.stdout.closed)


class BackendDiagnosticsTest(unittest.TestCase):
    def logs(self, *entries):
        return '\n'.join(f'{stamp} {message}' for stamp, message in entries)

    def collect(self, output, *, created='2026-11-26T00:00:00Z'):
        with patch.object(report, 'run', return_value=created), \
             patch.object(report, 'stream_log_lines', return_value=iter(report.docker_log_lines(output))) as command:
            result = report.collect_backend_errors('a'*12, *report.period(NOW))
        self.assertEqual(command.call_args.args[0], ['docker', 'logs', '--timestamps', '--since',
                                                    sample()['start'], '--until', sample()['end'], 'a'*12])
        return result

    def test_counts_error_headers_with_or_without_stack_and_redacts_sensitive_values(self):
        result = self.collect(self.logs(
            ('2026-11-27T01:00:00Z', '2026-11-27T10:00:00.000+09:00 ERROR [requestId:private-user] 1 --- [http] Logger : secret-token'),
            ('2026-11-27T01:00:00Z', 'java.lang.IllegalStateException: secret-password'),
            ('2026-11-27T01:00:00Z', '\tat com.example.Service.call(Service.java:42)'),
            ('2026-11-27T01:00:00Z', 'Caused by: java.sql.SQLException: private-sql'),
            ('2026-11-27T02:00:00Z', '2026-11-27T11:00:00.000+09:00 INFO 1 --- Logger : body contains ERROR'),
            ('2026-11-27T03:00:00Z', '\x1b[32m2026-11-27T12:00:00.000+09:00\x1b[0m ERROR 1 --- Logger : no stack')))
        self.assertEqual(result['count'], 2)
        self.assertEqual(result['samples'][0]['at'], '2026-11-27T01:00:00+00:00')
        self.assertIn('Service.java:42', result['samples'][0]['trace'])
        self.assertIn('java.sql.SQLException', result['samples'][0]['trace'])
        self.assertIn('예외 스택 없음', result['samples'][1]['trace'])
        for value in ('private-user', 'secret-token', 'secret-password', 'private-sql'):
            self.assertNotIn(value, json.dumps(result))

    def test_report_boundaries_ignore_warn_info_and_stack_without_error_header(self):
        result = self.collect(self.logs(
            ('2026-11-26T23:59:59Z', '2026-11-26T23:59:59Z ERROR old'),
            ('2026-11-27T00:00:00Z', '2026-11-27T00:00:00Z ERROR included'),
            ('2026-11-27T01:00:00Z', '2026-11-27T01:00:00Z WARN warning'),
            ('2026-11-27T01:00:00Z', 'java.lang.RuntimeException: not part of previous ERROR'),
            ('2026-11-28T00:00:00Z', '2026-11-28T00:00:00Z ERROR next period')))
        self.assertEqual(result['count'], 1)
        self.assertNotIn('RuntimeException', result['samples'][0]['trace'])
        self.assertEqual(self.collect('')['count'], 0)

    def test_docker_nanoseconds_and_embedded_separator_preserve_log_record(self):
        for separator in ('\u2028', '\u2029', '\x85'):
            for suffix in ('', '\n'):
                with self.subTest(separator=repr(separator), trailing_newline=bool(suffix)):
                    output = self.logs(
                        ('2026-11-27T00:00:00.123456789Z',
                         f'2026-11-27T00:00:00Z ERROR first{separator}continued'),
                        ('2026-11-27T00:00:00.123456790Z',
                         '\tat com.example.Service.call(Service.java:42)'))
                    result = self.collect(output + suffix)
                    self.assertEqual(result['count'], 1)
                    self.assertFalse(result['truncated'])
                    self.assertFalse(result['errors'])
                    self.assertEqual(result['samples'][0]['at'], '2026-11-27T00:00:00.123456+00:00')
                    self.assertIn('Service.java:42', result['samples'][0]['trace'])

    def test_timestamp_precision_keeps_errors_inside_report_boundaries(self):
        for fraction, expected in (('', ''), ('.123', '.123000'), ('.123456', '.123456'),
                                   ('.1234567', '.123456'), ('.12345678', '.123456'),
                                   ('.123456789', '.123456'), ('.999999999', '.999999')):
            with self.subTest(fraction=fraction):
                result = self.collect(self.logs(
                    (f'2026-11-26T23:59:59{fraction}Z', '2026-11-26T23:59:59Z ERROR old'),
                    (f'2026-11-27T00:00:00{fraction}Z', '2026-11-27T00:00:00Z ERROR included'),
                    (f'2026-11-28T00:00:00{fraction}Z', '2026-11-28T00:00:00Z ERROR next period')))
                self.assertEqual(result['count'], 1)
                self.assertFalse(result['errors'])
                self.assertEqual(result['samples'][0]['at'], f'2026-11-27T00:00:00{expected}+00:00')

    def test_unavailable_and_malformed_logs_are_not_reported_as_healthy(self):
        self.assertIsNone(report.collect_backend_errors(None, *report.period(NOW))['count'])
        with patch.object(report, 'run', side_effect=report.ReportError('secret')), \
             patch.object(report, 'stream_log_lines', side_effect=report.ReportError('로그 조회 실패')):
            result = report.collect_backend_errors('a'*12, *report.period(NOW))
        self.assertIsNone(result['count'])
        self.assertNotIn('secret', json.dumps(result))
        malformed = self.collect('bad-timestamp secret')
        self.assertTrue(malformed['errors'])
        for value in (result, malformed, dict(malformed, count=0, errors=[], truncated=True)):
            data = sample(); data['backendErrors'] = value
            subject, body = report.summarize(data, NOW, UTC)
            self.assertIn('확인 필요', subject)
            self.assertIn('백엔드 오류 로그', body)

    def test_count_and_sample_limits_do_not_limit_collected_lines(self):
        line = '2026-11-27T01:00:00Z 2026-11-27T01:00:00Z FATAL error'
        with patch.object(report, 'BACKEND_SAMPLE_LIMIT', 2):
            result = self.collect('\n'.join([line]*10001))
        self.assertEqual(result['count'], 10001)
        self.assertEqual(result['collectedLines'], 10001)
        self.assertFalse(result['truncated'])
        self.assertEqual(len(result['samples']), 2)
        result = self.collect(line + '\n' + '\n'.join(
            '2026-11-27T01:00:00Z \tat com.example.Service.call(Service.java:42)' for _ in range(205)))
        self.assertEqual(len(result['samples'][0]['trace'].splitlines()), 200)

    def test_retention_unknown_and_replaced_container_are_never_full_day_zero(self):
        for created, expected in [('2026-11-26T00:00:00Z', 'unverified'),
                                  ('2026-11-27T00:00:00Z', 'unverified'),
                                  ('2026-11-27T12:00:00Z', 'incomplete'),
                                  ('2026-11-28T01:00:00Z', 'incomplete'),
                                  ('bad-timestamp', 'incomplete')]:
            with self.subTest(created=created):
                result = self.collect('', created=created)
                self.assertEqual(result['count'], 0)
                self.assertEqual(result['coverage'], expected)
                data = sample(); data['backendErrors'] = result
                subject, body = report.summarize(data, NOW, UTC)
                self.assertIn('[정상]' if expected == 'unverified' else '[확인 필요]', subject)
                self.assertIn('전체 구간 로그 보존: 확인 불가', body)
        result = self.collect('bad-timestamp secret', created='2026-11-27T12:00:00Z')
        self.assertEqual(len(result['errors']), 2)
        self.assertNotIn('secret', str(result))
        self.assertEqual(result['containerCreatedAt'], '2026-11-27T12:00:00+00:00')

    def test_unverified_retention_does_not_hide_observed_errors_or_collection_failure(self):
        result = self.collect('2026-11-27T01:00:00Z 2026-11-27T01:00:00Z ERROR synthetic')
        self.assertEqual(result['coverage'], 'unverified')
        data = sample(); data['backendErrors'] = result
        self.assertIn('[확인 필요]', report.summarize(data, NOW, UTC)[0])
        for changes in ({'count': None}, {'truncated': True}, {'errors': ['수집 실패']},
                        {'coverage': 'incomplete'}, {'coverage': 'unavailable'}):
            with self.subTest(changes=changes):
                data['backendErrors'] = dict(count=0, coverage='unverified', errors=[], truncated=False)
                data['backendErrors'].update(changes)
                self.assertIn('[확인 필요]', report.summarize(data, NOW, UTC)[0])

    def test_interrupted_collection_keeps_error_count_and_redacted_samples(self):
        for code in ('LogLimitExceeded', None):
            def interrupted():
                yield '2026-11-27T01:00:00Z 2026-11-27T01:00:00Z ERROR secret'
                yield '2026-11-27T01:00:00Z java.lang.RuntimeException: secret'
                raise report.ReportError('수집 중단', code=code)
            with self.subTest(code=code), patch.object(report, 'run', return_value='2026-11-26T00:00:00Z'), \
                 patch.object(report, 'stream_log_lines', side_effect=lambda arguments: interrupted()):
                result = report.collect_backend_errors('a'*12, *report.period(NOW))
            self.assertEqual(result['count'], 1)
            self.assertEqual(result['collectedLines'], 2)
            self.assertEqual(result['coverage'], 'incomplete')
            self.assertEqual(result['truncated'], code == 'LogLimitExceeded')
            self.assertIn('RuntimeException', result['samples'][0]['trace'])
            self.assertNotIn('secret', str(result))

    def test_missing_timestamp_separator_breaks_stack_association_and_marks_incomplete(self):
        result = self.collect(self.logs(
            ('2026-11-27T01:00:00Z', '2026-11-27T01:00:00Z ERROR first')) +
            '\n2026-11-27T01:00:00Z\n2026-11-27T01:00:00Z\n' +
            self.logs(('2026-11-27T01:00:00Z', 'java.lang.RuntimeException: secret')))
        self.assertEqual(result['count'], 1)
        self.assertEqual(len(result['errors']), 1)
        self.assertEqual(result['coverage'], 'incomplete')
        self.assertNotIn('RuntimeException', result['samples'][0]['trace'])

    def test_backend_mail_preview_no_error_suppression_and_independent_delivery(self):
        data = sample()
        diagnostics = self.collect('2026-11-27T01:00:00Z 2026-11-27T01:00:00Z ERROR test')
        data['backendErrors'] = diagnostics
        with patch.object(report, 'collect', return_value=data), \
             patch.object(report, 'collect_failures', return_value=None), \
             patch.object(report, 'send_report', return_value='sent') as send:
            with patch.object(sys, 'argv', ['report', '--send']), redirect_stdout(io.StringIO()):
                self.assertEqual(report.main(), 0)
            self.assertEqual(send.call_count, 2)
            self.assertEqual(send.call_args.args[4].name, 'backend-diagnostics')
            self.assertEqual(send.call_args.kwargs['attachment_name'], 'backend-errors.json')
            self.assertEqual(send.call_args.kwargs['attachment'], diagnostics)
            send.reset_mock()
            with patch.object(sys, 'argv', ['report', '--now', NOW.isoformat()]), redirect_stdout(io.StringIO()) as output:
                self.assertEqual(report.main(), 0)
            send.assert_not_called()
            self.assertIn('백엔드 오류 진단 메일 첨부 미리보기', output.getvalue())
            data['backendErrors']['count'] = 0
            with patch.object(sys, 'argv', ['report', '--send']), redirect_stdout(io.StringIO()):
                self.assertEqual(report.main(), 0)
            send.assert_called_once()
            data['backendErrors']['count'] = 1
            send.reset_mock()
            send.side_effect = ['sent', report.ReportError('batch failure'), 'sent']
            with patch.object(report, 'collect_failures', return_value={'executions': []}), \
                 patch.object(sys, 'argv', ['report', '--send']), redirect_stdout(io.StringIO()) as output, \
                 redirect_stderr(io.StringIO()):
                self.assertEqual(report.main(), 1)
            self.assertEqual(send.call_count, 3)
            self.assertIn('백엔드 오류 진단: sent', output.getvalue())

    def test_backend_mime_filename_and_receipts_do_not_collide_with_batch(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            requests = []
            def execute(arguments, **kwargs):
                requests.append(json.loads(Path(arguments[arguments.index('--cli-input-json')+1][7:]).read_text()))
                return '{"MessageId":"test"}'
            with patch.object(report, 'run', side_effect=execute):
                for folder, filename in [('diagnostics', 'batch-failures.json'), ('backend-diagnostics', 'backend-errors.json')]:
                    args = ('s', 'b', *report.period(NOW), root / folder,
                            'sender@example.com', 'operator@example.com', 'ap-northeast-2')
                    self.assertEqual(report.send_report(*args, attachment={'count':1}, attachment_name=filename), 'sent')
                    self.assertEqual(report.send_report(*args, attachment={}, attachment_name=filename), 'already-sent')
            self.assertEqual(len(requests), 2)
            mime = BytesParser(policy=policy.default).parsebytes(base64.b64decode(requests[1]['Content']['Raw']['Data']))
            attachment = next(mime.iter_attachments())
            self.assertEqual(attachment.get_filename(), 'backend-errors.json')
            self.assertEqual(json.loads(attachment.get_payload(decode=True)), {'count':1})


class DeliveryTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name)
        self.start, self.end = report.period(NOW)

    def send(self, **kwargs):
        return report.send_report('주제', '본문', self.start, self.end, self.directory,
                                  'sender@example.com', 'operator@example.com', 'ap-northeast-2', **kwargs)

    def test_single_recipient_send_and_same_day_deduplication(self):
        requests = []
        paths = []
        def accept(arguments, **kwargs):
            path = Path(arguments[arguments.index('--cli-input-json') + 1].removeprefix('file://'))
            paths.append(path)
            self.assertEqual(path.parent, self.directory)
            self.assertEqual(stat.S_IMODE(path.stat().st_mode), 0o600)
            requests.append(json.loads(path.read_text()))
            self.assertNotIn('input', kwargs)
            return '{"MessageId":"synthetic-message"}'
        with patch.object(report, 'run', side_effect=accept) as command:
            self.assertEqual(self.send(), 'sent')
            self.assertEqual(self.send(), 'already-sent')
            command.assert_called_once()
        request = requests[0]
        self.assertFalse(paths[0].exists())
        self.assertEqual(request['Destination'], {'ToAddresses':['operator@example.com']})
        self.assertEqual(request['Content']['Simple']['Body']['Text']['Charset'], 'UTF-8')
        self.assertEqual(command.call_args.kwargs['env']['AWS_MAX_ATTEMPTS'], '1')
        path = self.directory / '2026-11-28.json'
        self.assertEqual(stat.S_IMODE(path.stat().st_mode), 0o600)
        self.assertEqual(json.loads(path.read_text())['status'], 'sent')

    @unittest.skipUnless(shutil.which('aws'), 'AWS CLI 필요')
    def test_real_aws_cli_reads_the_request_without_sending_email(self):
        def validate(arguments, **kwargs):
            result = subprocess.run([*arguments, '--generate-cli-skeleton', 'output'],
                                    capture_output=True, text=True, timeout=20, env=kwargs['env'])
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertIn('MessageId', json.loads(result.stdout))
            return '{"MessageId":"synthetic-validated"}'
        with patch.object(report, 'run', side_effect=validate):
            self.assertEqual(self.send(), 'sent')

    def test_uncertain_send_never_automatically_retries_and_can_be_explicitly_retried(self):
        for failure in (report.ReportError('hidden'), '{}', 'bad-json', '[]'):
            state = self.directory / '2026-11-28.json'
            if state.exists(): state.unlink()
            with patch.object(report, 'run', side_effect=failure if isinstance(failure, Exception) else None, return_value=failure) as command:
                with self.assertRaises(report.ReportError): self.send()
                with self.assertRaisesRegex(report.ReportError, '접수 여부 불명'): self.send()
                self.assertEqual(command.call_count, 1)
            self.assertEqual(json.loads(state.read_text())['status'], 'uncertain')
            self.assertEqual(list(self.directory.glob('.ses-*.json')), [])
            with patch.object(report, 'run', return_value='{"MessageId":"synthetic-retry"}'):
                self.assertEqual(self.send(retry_uncertain=True), 'sent')

    def test_invalid_address_and_corrupt_state_stop_before_aws(self):
        for value in (None, '', 'Name <a@example.com>', 'a@example.com\nBcc:x@example.com', 'a@example.com,b@example.com'):
            with self.subTest(value=value), self.assertRaises(report.ReportError): report.email_address(value)
        for state in ({}, [], {'status':'sent'}, {'status':'other','end':self.end.isoformat()}):
            (self.directory / '2026-11-28.json').write_text(json.dumps(state))
            with patch.object(report, 'run') as command, self.assertRaises(report.ReportError): self.send()
            command.assert_not_called()
        with self.assertRaises(report.ReportError):
            report.send_report('s', 'b', self.start, self.end, self.directory, 'a@example.com', 'b@example.com', 'invalid')

    def test_ses_denial_is_recorded_without_retry_or_raw_error_payload(self):
        stderr = 'An error occurred (AccessDeniedException) when calling SendEmail: synthetic-private-identity ses:SendRawEmail'
        with patch.object(report.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', stderr)) as command:
            with self.assertRaisesRegex(report.ReportError, 'ses:SendRawEmail'): self.send(attachment={'executions':[]})
            with self.assertRaisesRegex(report.ReportError, '접수 여부 불명'): self.send(attachment={})
        command.assert_called_once()
        state = json.loads((self.directory / '2026-11-28.json').read_text())
        self.assertEqual(state['status'], 'uncertain')
        self.assertEqual(state['errorCode'], 'AccessDeniedException')
        self.assertNotIn('synthetic-private-identity', json.dumps(state))
        self.assertEqual(list(self.directory.glob('.ses-*.json')), [])

    def test_parallel_lock_and_failed_state_write_do_not_send(self):
        with report.locked(self.directory), self.assertRaises(report.ReportError):
            with report.locked(self.directory): pass
        with patch.object(report, 'save_state', side_effect=OSError('disk full')), patch.object(report, 'run') as command, self.assertRaises(OSError):
            self.send()
        command.assert_not_called()


class FailureDiagnosticsTest(unittest.TestCase):
    def failure(self, **changes):
        return dict(sample()['jobs'][0], name='foodSearchPreferenceAggregationJob', id=42,
                    status='FAILED', **changes)

    def data(self):
        data = sample()
        data['jobs'].append(self.failure())
        return data

    def logs(self, name='foodSearchPreferenceAggregationJob'):
        return (f'2026-11-27T03:00:02.123456789Z 2026-11-27T03:00:02Z ERROR 1 --- [main] Batch : {name}\n'
                '2026-11-27T03:00:02.123456789Z java.lang.IllegalStateException: arbitrary-sensitive-value\n'
                '2026-11-27T03:00:02.123456789Z \tat com.example.Batch.run(Batch.java:12)\n'
                '2026-11-27T03:00:02.123456789Z Caused by: java.sql.SQLException: password=synthetic-secret\n')

    def test_terminal_selection_includes_recovered_failures_and_unrecovered_latest(self):
        data = self.data()
        old = dict(self.failure(), id=20, createdAt='2026-11-20T01:00:00', endedAt='2026-11-20T02:00:00')
        data['jobs'].append(old)
        data['jobs'].append(dict(old, name='appleTokenRevocationJob', id=21, status='UNKNOWN'))
        data['jobs'].append(dict(old, name='appleCredentialReencryptionJob', id=22, status='STARTED'))
        data['jobs'].append(dict(self.failure(), id=43, status='COMPLETED'))
        self.assertEqual({row['id'] for row in report.failed_executions(data, UTC)}, {21, 42})
        for status in ('STOPPED', 'ABANDONED'):
            data['jobs'][1]['status'] = status
            self.assertIn(42, {row['id'] for row in report.failed_executions(data, UTC)})
        data['jobs'][1]['endedAt'] = data['end']
        self.assertNotIn(42, {row['id'] for row in report.failed_executions(data, UTC)})
        self.assertIsNone(report.collect_failures(sample(), NOW, UTC, 'app', 'infra'))

    def test_trace_never_sends_free_text_credentials_sql_or_user_values(self):
        trace = report.diagnostic_trace('java.sql.SQLException: arbitrary-sensitive-value\n'
                                        'select * from members where email=synthetic@example.com\n'
                                        '\tat com.example.Batch.run(Batch.java:12)\n'
                                        'Caused by: java.lang.IllegalStateException: secret\n'
                                        'Caused by: com.mysql.cj.jdbc.exceptions.MysqlDataTruncation: secret\n'
                                        'Suppressed: java.io.IOException: hidden\n'
                                        '\tat com.example.Batch.call(Native Method)\n'
                                        '\t... 4 more')
        for allowed in ('java.sql.SQLException', 'Batch.java:12', 'Caused by:', 'MysqlDataTruncation', 'Suppressed:', 'Native Method', '... 4 more'):
            self.assertIn(allowed, trace)
        for hidden in ('arbitrary-sensitive-value', 'select', 'members', 'synthetic@', 'secret', 'hidden'):
            self.assertNotIn(hidden, trace)
        self.assertIn('생략', report.diagnostic_trace(None))

    def test_first_exception_filters_time_and_marks_concurrent_candidates(self):
        execution = self.failure()
        logs = ('bad-log-line\n2026-11-26T03:00:02Z java.lang.Exception: old\n'
                '2026-11-27T03:00:02Z java.lang.Exception: header-rotated-out\n' + self.logs())
        first = report.first_exception(logs, execution, UTC, [])
        self.assertIn('이름 일치', first['status'])
        self.assertEqual(first['at'], '2026-11-27T03:00:02.123456+00:00')
        self.assertIn('IllegalStateException', first['trace'])
        self.assertNotIn('arbitrary-sensitive-value', first['trace'])
        candidate = report.first_exception(self.logs('unrelatedJob'), execution, UTC, [])
        self.assertIn('연관 미확인', candidate['status'])
        execution['endedAt'] = None
        self.assertIn('종료 시각 없음', report.first_exception(logs, execution, UTC, [])['status'])
        self.assertIn('예외 스택 없음', report.first_exception('', self.failure(), UTC, [])['status'])
        # 메타데이터 KST와 Docker UTC를 독립 해석
        execution = dict(self.failure(), startedAt='2026-11-27T12:00:01', endedAt='2026-11-27T12:10:00')
        self.assertIn('이름 일치', report.first_exception(self.logs(), execution, report.KST, [])['status'])

    def test_collection_keeps_job_level_failure_and_steps_and_bounds_logs(self):
        details = [{'id':42, 'exitCode':'FAILED', 'exitMessage':'java.lang.IllegalStateException: sensitive',
                    'stepId':7, 'stepName':'foodSearchPreferenceAggregationStep', 'stepStatus':'FAILED',
                    'stepExitCode':'FAILED', 'stepExitMessage':'java.sql.SQLException: sensitive',
                    'read':100, 'write':0, 'rollback':1},
                   {'id':42, 'exitCode':'FAILED', 'exitMessage':'java.lang.IllegalStateException: sensitive',
                    'stepId':None}]
        with patch.object(report, 'container', return_value='a'*12), \
             patch.object(report, 'query', return_value=details) as query, \
             patch.object(report, 'run', return_value=self.logs()) as command:
            result = report.collect_failures(self.data(), NOW, UTC, 'app', 'infra')
        item = result['executions'][0]
        self.assertEqual(item['id'], 42)
        self.assertEqual(item['steps'][0]['read'], 100)
        self.assertEqual(item['steps'][0]['rollback'], 1)
        self.assertIn('SQLException', item['steps'][0]['EXIT_MESSAGE'])
        self.assertIn('IllegalStateException', item['firstException']['trace'])
        self.assertNotIn('sensitive', json.dumps(result))
        self.assertIn('READ ONLY', query.call_args.args[1])
        self.assertIn('10000', command.call_args.args[0])
        self.assertIn('2>&1', command.call_args.args[0][2])

    def test_partial_failures_are_attached_without_exposing_command_output(self):
        with patch.object(report, 'container', side_effect=report.ReportError('sensitive')):
            result = report.collect_failures(self.data(), NOW, UTC, 'app', 'infra')
        self.assertEqual(len(result['errors']), 2)
        self.assertEqual(result['executions'][0]['steps'], [])
        self.assertIn('로그 조회 실패', result['executions'][0]['firstException']['status'])
        self.assertNotIn('sensitive', json.dumps(result))
        for ids in ([], [0], ['1); DELETE FROM members'], [True]):
            with self.assertRaises(report.ReportError): report.failure_sql(ids)

    def test_multiple_executions_keep_details_separate_and_nonstandard_values_private(self):
        data = self.data()
        data['jobs'].append(dict(self.failure(), id=43, name='appleTokenRevocationJob'))
        detail = {'id':43, 'exitCode':'synthetic-secret', 'exitMessage':None,
                  'stepId':7, 'stepName':'synthetic secret', 'stepStatus':'synthetic-secret',
                  'stepExitCode':'synthetic-secret', 'stepExitMessage':None,
                  'read':0, 'write':0, 'rollback':0}
        with patch.object(report, 'container', return_value='a'*12), \
             patch.object(report, 'query', return_value=[detail]), \
             patch.object(report, 'run', side_effect=report.ReportError('sensitive')):
            result = report.collect_failures(data, NOW, UTC, 'app', 'infra')
        self.assertEqual(result['executions'][0]['steps'], [])
        self.assertEqual(result['executions'][1]['steps'][0]['id'], 7)
        self.assertNotIn('synthetic', json.dumps(result))
        self.assertEqual(result['errors'], ['Batch 컨테이너 로그 조회 실패'])
        with patch.object(report, 'container', return_value='a'*12), \
             patch.object(report, 'query', side_effect=report.ReportError('sensitive')), \
             patch.object(report, 'run', return_value=self.logs()):
            result = report.collect_failures(self.data(), NOW, UTC, 'app', 'infra')
        self.assertEqual(result['errors'], ['실패 Job/Step EXIT_MESSAGE 조회 실패'])
        self.assertIn('IllegalStateException', result['executions'][0]['firstException']['trace'])

    def test_diagnostic_mime_and_delivery_state_are_separate_from_daily_summary(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            start, end = report.period(NOW)
            requests = []
            def accept(arguments, **kwargs):
                requests.append(json.loads(Path(arguments[arguments.index('--cli-input-json') + 1][7:]).read_text()))
                return '{"MessageId":"synthetic-receipt"}'
            with patch.object(report, 'run', side_effect=accept):
                args = ('진단', '본문', start, end)
                sender = ('sender@example.com', 'operator@example.com', 'ap-northeast-2')
                report.send_report(*args, root, *sender)
                report.send_report(*args, root / 'diagnostics', *sender, attachment={'executions':[{'id':42}]})
                self.assertEqual(report.send_report(*args, root / 'diagnostics', *sender, attachment={}), 'already-sent')
            self.assertEqual(len(requests), 2)
            mime = BytesParser(policy=policy.default).parsebytes(base64.b64decode(requests[1]['Content']['Raw']['Data']))
            self.assertEqual(str(mime['Subject']), '진단')
            self.assertEqual(str(mime['To']), 'operator@example.com')
            attachment = list(mime.iter_attachments())[0]
            self.assertEqual(attachment.get_filename(), 'batch-failures.json')
            self.assertEqual(json.loads(attachment.get_payload(decode=True)), {'executions':[{'id':42}]})
            with self.assertRaises(report.ReportError), patch.object(report, 'run') as command:
                report.send_report(*args, root / 'oversize', *sender, attachment={'payload':'x'*8_000_000})
            command.assert_not_called()
            self.assertFalse((root / 'oversize' / '2026-11-28.json').exists())

    @unittest.skipUnless(shutil.which('aws'), 'AWS CLI 필요')
    def test_real_aws_cli_accepts_raw_attachment_without_sending(self):
        with tempfile.TemporaryDirectory() as directory:
            def validate(arguments, **kwargs):
                result = subprocess.run([*arguments, '--generate-cli-skeleton', 'output'],
                                        capture_output=True, text=True, timeout=20, env=kwargs['env'])
                self.assertEqual(result.returncode, 0, result.stderr)
                return '{"MessageId":"synthetic-validated"}'
            with patch.object(report, 'run', side_effect=validate):
                self.assertEqual(report.send_report('진단', '본문', *report.period(NOW), Path(directory),
                                                    'sender@example.com', 'operator@example.com', 'ap-northeast-2',
                                                    attachment={'executions':[{'id':42}]}), 'sent')

    def test_main_sends_separate_diagnostics_after_summary_and_previews_without_sending(self):
        with patch.object(report, 'collect', return_value=self.data()), \
             patch.object(report, 'collect_failures', return_value={'executions':[{'id':42}]}), \
             patch.object(report, 'send_report', return_value='sent') as send:
            with patch.object(sys, 'argv', ['report', '--send']), redirect_stdout(io.StringIO()):
                self.assertEqual(report.main(), 0)
            self.assertEqual(send.call_count, 2)
            self.assertEqual(send.call_args.kwargs['attachment'], {'executions':[{'id':42}]})
            self.assertEqual(send.call_args.args[4].name, 'diagnostics')
            send.reset_mock()
            with patch.object(sys, 'argv', ['report', '--now', NOW.isoformat()]), redirect_stdout(io.StringIO()) as output:
                self.assertEqual(report.main(), 0)
            self.assertIn('별도 진단 메일 첨부 미리보기', output.getvalue())
            send.assert_not_called()


class InstallationTest(unittest.TestCase):
    def test_timer_is_explicit_korean_nine_am_and_environment_is_private(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(installer.subprocess, 'run') as systemctl:
            root = Path(directory); config = root / 'operations-report.env'; units = root / 'units'
            installer.install(units, config, 'sender@example.com', 'operator@example.com', 'ap-northeast-2', 'UTC')
            installer.install(units, config, 'sender@example.com', 'operator@example.com', 'ap-northeast-2', 'UTC')
            self.assertIn('09:00:00 Asia/Seoul', (units / f'{installer.NAME}.timer').read_text())
            self.assertIn(' --send', (units / f'{installer.NAME}.service').read_text())
            environment_line = next(line for line in (units / f'{installer.NAME}.service').read_text().splitlines()
                                    if line.startswith('EnvironmentFile='))
            self.assertEqual(environment_line, f'EnvironmentFile={config.resolve()}')
            self.assertEqual(stat.S_IMODE(config.stat().st_mode), 0o600)
            self.assertEqual(systemctl.call_count, 4)
            original = config.read_bytes()
            with self.assertRaises(ValueError):
                installer.install(units, config, 'changed@example.com', 'operator@example.com', 'ap-northeast-2', 'UTC')
            self.assertEqual(config.read_bytes(), original)

    def test_ambiguous_environment_path_fails_before_writing_or_activating(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(installer.subprocess, 'run') as systemctl:
            root = Path(directory)
            for filename in ('with space.env', 'with"quote.env', 'with\\slash.env', 'with\nline.env'):
                with self.subTest(filename=filename), self.assertRaises(ValueError):
                    installer.install(root / 'units', root / filename, 'a@example.com', 'b@example.com', 'ap-northeast-2', 'UTC')
                self.assertFalse((root / filename).exists())
            systemctl.assert_not_called()

    def test_custom_units_and_existing_environment_are_preserved_before_mutation(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(installer.subprocess, 'run') as systemctl:
            root = Path(directory); config = root / 'settings.env'; units = root / 'units'; units.mkdir()
            service = units / f'{installer.NAME}.service'; service.write_text('custom service')
            with self.assertRaises(ValueError):
                installer.install(units, config, 'a@example.com', 'b@example.com', 'ap-northeast-2', 'UTC')
            self.assertFalse(config.exists())
            self.assertEqual(service.read_text(), 'custom service')
            systemctl.assert_not_called()
            with self.assertRaises(ValueError): installer.preserve_or_create(service, 'replacement', 0o644)
            self.assertEqual(service.read_text(), 'custom service')
        with self.assertRaises(Exception): installer.configuration('bad', 'b@example.com', 'ap-northeast-2', 'UTC')
        with self.assertRaises(Exception): installer.configuration('a@example.com', 'b@example.com', 'invalid', 'UTC')


class DeploymentContractTest(unittest.TestCase):
    @unittest.skipUnless(shutil.which('jq'), '배포 runner의 jq 필요')
    def test_deployment_transfers_exact_scripts_in_bounded_chunks_and_can_disable(self):
        workflow = (ROOT / '.github/workflows/server-deploy.yml').read_text()
        section = workflow.split('- name: Configure daily operations email', 1)[1].split('- name: Sync legal', 1)[0]
        self.assertIn("vars.OPS_REPORT_ENABLED || 'false'", section)
        self.assertIn('secrets.OPS_REPORT_FROM_EMAIL', section)
        first = section.index("'def transfer(")
        last = section.index("])}')", first)
        program = section[first + 1:last + 3]
        expected = {name: base64.b64encode((ROOT / 'deploy' / name).read_bytes()).decode()
                    for name in ('daily-operations-report.py', 'install-operations-report.py')}
        for enabled in ('true', 'false'):
            arguments = ['jq', '-n']
            values = {'report':expected['daily-operations-report.py'], 'installer':expected['install-operations-report.py'],
                      'enabled':enabled,'sender':'sender@example.com','recipient':'operator+reports@example.com',
                      'region':'ap-northeast-2','zone':'UTC','metadata_zone':'Asia/Seoul'}
            for key, value in values.items(): arguments.extend(['--arg', key, value])
            parameters = json.loads(subprocess.check_output([*arguments, program], text=True))
            reconstructed = {name: '' for name in expected}
            for command in parameters['commands']:
                tokens = shlex.split(command)
                if tokens[:2] == ['printf','%s']:
                    self.assertLessEqual(len(tokens[2]), 12000)
                    for name in expected:
                        if tokens[-1].endswith(name + '.b64.tmp'):
                            reconstructed[name] += tokens[2]
            self.assertEqual(reconstructed, expected)
            activation = shlex.split(parameters['commands'][-1])
            self.assertEqual(activation[2], 'install' if enabled == 'true' else 'disable')
            if enabled == 'true':
                self.assertEqual(activation[activation.index('--to-email') + 1], 'operator+reports@example.com')
                self.assertEqual(activation[activation.index('--metadata-time-zone') + 1], 'Asia/Seoul')

    def test_iam_template_limits_sender_and_recipient(self):
        policy = json.loads((ROOT / 'deploy/operations-report-send-policy.json').read_text())
        statement = policy['Statement'][0]
        self.assertEqual(set(statement['Action']), {'ses:SendEmail', 'ses:SendRawEmail'})
        self.assertEqual(statement['Condition']['StringEquals']['ses:FromAddress'], '<VERIFIED_SENDER>')
        self.assertEqual(statement['Condition']['ForAllValues:StringEquals']['ses:Recipients'], ['<REPORT_RECIPIENT>'])


class EntryPointTest(unittest.TestCase):
    def test_schedule_is_always_korean_while_legacy_metadata_fallback_is_preserved(self):
        for legacy_zone, metadata_zone, expected in [('UTC', None, UTC), ('Asia/Seoul', None, report.KST),
                                                    ('UTC', 'Asia/Seoul', report.KST)]:
            environment = {'OPS_REPORT_BATCH_TIME_ZONE':legacy_zone}
            if metadata_zone:
                environment['OPS_REPORT_METADATA_TIME_ZONE'] = metadata_zone
            with patch.dict(os.environ, environment, clear=True), \
                 patch.object(sys, 'argv', ['report', '--now', NOW.isoformat()]), \
                 patch.object(report, 'collect', return_value=sample()) as collect, \
                 patch.object(report, 'send_report') as send, redirect_stdout(io.StringIO()) as output:
                self.assertEqual(report.main(), 0)
            self.assertEqual(collect.call_args.args[1], report.KST)
            self.assertEqual(str(collect.call_args.kwargs['metadata_zone']), str(expected))
            self.assertIn('배치 예약 시간대: Asia/Seoul', output.getvalue())
            send.assert_not_called()

    def test_local_failure_does_not_expose_filesystem_or_config_values(self):
        with patch.object(sys, 'argv', ['report']), \
             patch.object(report, 'collect', side_effect=OSError('synthetic-private-path')), \
             redirect_stderr(io.StringIO()) as error:
            self.assertEqual(report.main(), 1)
        self.assertIn('설정·발송 기록·서비스 접근 권한', error.getvalue())
        self.assertNotIn('synthetic-private-path', error.getvalue())

    def test_diagnostic_permission_failure_preserves_summary_receipt_and_safe_error(self):
        stderr = 'An error occurred (AccessDeniedException) when calling SendEmail: synthetic-private-identity ses:SendRawEmail'
        with tempfile.TemporaryDirectory() as directory:
            calls = 0
            def response(*args, **kwargs):
                nonlocal calls
                calls += 1
                return subprocess.CompletedProcess([], 0, '{"MessageId":"synthetic-summary"}', '') if calls == 1 else subprocess.CompletedProcess([], 1, '', stderr)
            with patch.object(sys, 'argv', ['report', '--send', '--state-directory', directory]), \
                 patch.dict(os.environ, {'OPS_REPORT_FROM_EMAIL':'sender@example.com', 'OPS_REPORT_TO_EMAIL':'operator@example.com'}), \
                 patch.object(report, 'collect', return_value=sample()), \
                 patch.object(report, 'collect_failures', return_value={'executions':[{'id':42}]}), \
                 patch.object(report.subprocess, 'run', side_effect=response), \
                 redirect_stdout(io.StringIO()) as output, redirect_stderr(io.StringIO()) as error:
                self.assertEqual(report.main(), 1)
            self.assertEqual(output.getvalue(), '운영 요약: sent\n')
            self.assertIn('SES 오류 코드: AccessDeniedException', error.getvalue())
            self.assertIn('ses:SendRawEmail', error.getvalue())
            self.assertNotIn('synthetic-private-identity', error.getvalue())

    def test_preview_never_sends_and_naive_or_send_override_is_rejected(self):
        with patch.object(sys, 'argv', ['report', '--now', NOW.isoformat()]), patch.object(report, 'collect', return_value=sample()), patch.object(report, 'send_report') as send, redirect_stdout(io.StringIO()) as output:
            self.assertEqual(report.main(), 0)
        self.assertIn('메추리 매일 운영 요약', output.getvalue())
        send.assert_not_called()
        for args in (['--now','2026-11-28T09:00:00'], ['--send','--now',NOW.isoformat()]):
            with patch.object(sys, 'argv', ['report', *args]), redirect_stderr(io.StringIO()):
                self.assertEqual(report.main(), 1)

    def test_send_and_installer_entrypoints(self):
        with patch.object(sys, 'argv', ['report', '--send']), patch.object(report, 'collect', return_value=sample()), patch.object(report, 'send_report', return_value='sent') as send, redirect_stdout(io.StringIO()):
            self.assertEqual(report.main(), 0)
        send.assert_called_once()
        with patch.object(sys, 'argv', ['installer','install']), patch.object(installer, 'install') as install, redirect_stdout(io.StringIO()):
            self.assertEqual(installer.main(), 0)
        install.assert_called_once()
        with tempfile.TemporaryDirectory() as directory:
            for exists in (False, True):
                if exists: (Path(directory) / f'{installer.NAME}.timer').touch()
                with patch.object(sys, 'argv', ['installer','disable','--unit-directory',directory]), patch.object(installer.subprocess, 'run') as command, redirect_stdout(io.StringIO()):
                    self.assertEqual(installer.main(), 0)
                    self.assertEqual(command.call_count, int(exists))
        with patch.object(sys, 'argv', ['installer','install']), patch.object(installer, 'install', side_effect=ValueError('hidden')), redirect_stderr(io.StringIO()) as error:
            self.assertEqual(installer.main(), 1)
        self.assertNotIn('hidden', error.getvalue())


if __name__ == '__main__':
    unittest.main()
