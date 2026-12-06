"""개인정보 조회 제한과 감사 외부 전송의 성공·실패·재시도 검증."""
import contextlib
from datetime import datetime, timezone
import importlib.util
import io
import json
import os
from pathlib import Path
import subprocess
import runpy
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('privacy_support', ROOT / 'scripts/privacy_support.py')
tool = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(tool)
NOW = datetime(2026, 12, 5, tzinfo=timezone.utc)
MEMBER = '00000000-0000-4000-8000-000000000001'


class PrivacySupportTest(unittest.TestCase):
    def aws_result(self, operation, payload):
        if operation == 'describe-log-groups':
            return {'logGroups': [{'logGroupName': tool.GROUP, 'retentionInDays': 400}]}
        return {}

    def test_aws_private_request_file_is_readable_again_and_removed_on_failure(self):
        payload = {'logGroupName': tool.GROUP, 'logStreamName': tool.STREAM,
                   'logEvents': [{'timestamp': 1, 'message': 'synthetic-private-event'}]}
        for fails in (False, True):
            paths = []
            def run(command, **kwargs):
                path = Path(command[command.index('--cli-input-json') + 1].removeprefix('file://'))
                paths.append(path)
                self.assertEqual(0o600, path.stat().st_mode & 0o777)
                self.assertEqual(payload, json.loads(path.read_text()))
                self.assertEqual(payload, json.loads(path.read_text()))
                self.assertNotIn('synthetic-private-event', str(command))
                if fails:
                    raise subprocess.TimeoutExpired(command, 45)
                return subprocess.CompletedProcess(command, 0, '{}', '')
            with patch.object(tool.subprocess, 'run', side_effect=run):
                if fails:
                    with self.assertRaises(subprocess.TimeoutExpired):
                        tool.aws('put-log-events', payload)
                else:
                    self.assertEqual({}, tool.aws('put-log-events', payload))
            self.assertTrue(paths)
            self.assertTrue(all(not path.exists() for path in paths))

    @unittest.skipUnless(shutil.which('aws'), 'AWS CLI required for offline JSON parser check')
    def test_real_aws_cli_parses_request_without_network_or_credentials(self):
        run = subprocess.run
        def offline(command, **kwargs):
            env = dict(os.environ, AWS_EC2_METADATA_DISABLED='true', AWS_ACCESS_KEY_ID='synthetic',
                       AWS_SECRET_ACCESS_KEY='synthetic', AWS_CONFIG_FILE=os.devnull,
                       AWS_SHARED_CREDENTIALS_FILE=os.devnull)
            result = run(command + ['--generate-cli-skeleton', 'output'], env=env, **kwargs)
            self.assertEqual(0, result.returncode, 'AWS CLI rejected private request JSON')
            return result
        with patch.object(tool.subprocess, 'run', side_effect=offline):
            value = tool.aws('describe-log-groups', {'logGroupNamePrefix': tool.GROUP})
        self.assertIn('logGroups', value)

    def test_read_restricts_scope_uuid_and_ticket_before_contacting_database(self):
        with patch.object(tool, 'mysql', return_value=[{'auditId': 1}]) as mysql:
            self.assertEqual([{'auditId': 1}], tool.support(Path('unused'), MEMBER, 'profile', 'SUPPORT-1'))
            self.assertIn('privacy_support_read', mysql.call_args.args[1])
            for member, scope, ticket in [('bad', 'profile', 'SUPPORT-1'), (MEMBER, 'other', 'SUPPORT-1'),
                                          (MEMBER, 'profile', "x'); DELETE FROM member_profiles;--")]:
                with self.assertRaises(ValueError):
                    tool.support(Path('unused'), member, scope, ticket)
            self.assertEqual(1, mysql.call_count)

    def test_mysql_uses_private_existing_config_and_never_exposes_raw_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            config = Path(directory) / 'client.cnf'
            config.write_text('[client]\npassword=never-print-secret\n')
            config.chmod(0o644)
            with self.assertRaises(ValueError):
                tool.mysql(config, 'CALL example();')
            config.chmod(0o600)
            for docker in (False, True):
                with patch.object(tool.subprocess, 'run', return_value=subprocess.CompletedProcess([], 0, '{"id":1}\n', '')) as run:
                    self.assertEqual([{'id': 1}], tool.mysql(config, 'CALL example();', docker))
                    self.assertEqual('CALL example();', run.call_args.kwargs['input'])
                    self.assertNotIn('never-print-secret', str(run.call_args))
                    if docker:
                        self.assertIn('recommend-food-private', run.call_args.args[0])
                with patch.object(tool.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', 'never-print-secret')):
                    with self.assertRaisesRegex(ValueError, '감사 DB 요청 실패') as error:
                        tool.mysql(config, 'CALL example();', docker)
                    self.assertNotIn('never-print-secret', str(error.exception))
            link = Path(directory) / 'linked.cnf'
            link.symlink_to(config)
            with self.assertRaises(ValueError):
                tool.mysql(link, 'CALL example();')

    def test_export_advances_cursor_only_after_external_ack_and_sends_heartbeat(self):
        with tempfile.TemporaryDirectory() as directory, patch.object(tool, 'aws', side_effect=self.aws_result) as aws, \
                patch.object(tool, 'mysql', side_effect=[[{'id': 1, 'occurredAtUtc': '2020-01-01'}], [], []]) as mysql:
            state = Path(directory) / 'state'
            self.assertEqual(1, tool.export(Path('unused'), state, 400, now=lambda: NOW))
            self.assertEqual('1', (state / 'cursor').read_text())
            self.assertIn('privacy_audit_prune(1, 400)', mysql.call_args.args[1])
            puts = [call.args[1] for call in aws.call_args_list if call.args[0] == 'put-log-events']
            self.assertEqual(2, len(puts))
            self.assertEqual(int(NOW.timestamp() * 1000), puts[0]['logEvents'][0]['timestamp'])
            self.assertEqual('2020-01-01', json.loads(puts[0]['logEvents'][0]['message'])['occurredAtUtc'])
            self.assertEqual('heartbeat', json.loads(puts[-1]['logEvents'][0]['message'])['type'])

    def test_failed_upload_keeps_unexported_rows_and_checkpoint_for_retry(self):
        def fail_upload(operation, payload):
            if operation == 'put-log-events':
                raise ValueError('offline')
            return self.aws_result(operation, payload)
        with tempfile.TemporaryDirectory() as directory, patch.object(tool, 'aws', side_effect=fail_upload), \
                patch.object(tool, 'mysql', return_value=[{'id': 2}]) as mysql:
            state = Path(directory)
            (state / 'cursor').write_text('1')
            with self.assertRaises(ValueError):
                tool.export(Path('unused'), state, 400, now=lambda: NOW)
            self.assertEqual('1', (state / 'cursor').read_text())
            self.assertEqual(1, mysql.call_count)

    def test_missing_or_short_cloudwatch_retention_prevents_export_and_prune(self):
        for groups in ([], [{'logGroupName': tool.GROUP, 'retentionInDays': 120}]):
            with tempfile.TemporaryDirectory() as directory, \
                    patch.object(tool, 'aws', return_value={'logGroups': groups}), patch.object(tool, 'mysql') as mysql:
                with self.assertRaises(ValueError):
                    tool.export(Path('unused'), Path(directory), 400)
                mysql.assert_not_called()

    def test_large_backlog_is_bounded_and_leaves_next_batch_for_next_run(self):
        def database(config, sql, docker):
            if 'privacy_audit_prune' in sql:
                return []
            cursor = int(sql.split('(')[1].split(')')[0])
            return [{'id': cursor + 1}]
        with tempfile.TemporaryDirectory() as directory, patch.object(tool, 'aws', side_effect=self.aws_result), \
                patch.object(tool, 'mysql', side_effect=database) as mysql:
            state = Path(directory)
            self.assertEqual(20, tool.export(Path('unused'), state, 400, now=lambda: NOW))
            self.assertEqual('20', (state / 'cursor').read_text())
            self.assertEqual(21, mysql.call_count)
            self.assertIn('privacy_audit_prune(20, 400)', mysql.call_args.args[1])

    def test_rejected_events_and_failed_aws_calls_are_errors(self):
        results = [subprocess.CompletedProcess([], 1, '', 'private-secret'),
                   subprocess.CompletedProcess([], 0, '{"rejectedLogEventsInfo":{"tooOldLogEventEndIndex":0}}', '')]
        for result in results:
            with patch.object(tool.subprocess, 'run', return_value=result), self.assertRaises(ValueError) as error:
                tool.aws('put-log-events', {})
            self.assertNotIn('private-secret', str(error.exception))
        with patch.object(tool.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', 'ResourceAlreadyExistsException')):
            self.assertEqual({}, tool.aws('create-log-stream', {}))
        with patch.object(tool.subprocess, 'run', return_value=subprocess.CompletedProcess([], 0, '{"nextToken":"next"}', '')):
            self.assertEqual({'nextToken': 'next'}, tool.aws('put-log-events', {}))

    def test_export_rejects_bad_state_order_and_retention(self):
        for days, cursor, records in [(30, '0', []), (400, '-1', []), (400, '0', [{'id': 2}, {'id': 1}]),
                                      (400, '2', [{'id': 2}]), (400, '0', [{'id': '1'}])]:
            with tempfile.TemporaryDirectory() as directory, patch.object(tool, 'aws', side_effect=self.aws_result), \
                    patch.object(tool, 'mysql', return_value=records):
                state = Path(directory)
                (state / 'cursor').write_text(cursor)
                with self.assertRaises(ValueError):
                    tool.export(Path('unused'), state, days)
        with tempfile.TemporaryDirectory() as directory:
            state = Path(directory) / 'public'
            state.mkdir(mode=0o755)
            with self.assertRaises(ValueError):
                tool.export(Path('unused'), state, 400)

    def test_cli_refuses_file_output_and_sanitizes_failures(self):
        args = ['privacy_support.py', '--defaults-file', 'unused', 'read', '--member', MEMBER,
                '--scope', 'profile', '--ticket', 'SUPPORT-1']
        for tty in (False, True):
            with patch.object(sys, 'argv', args), patch.object(sys.stdout, 'isatty', return_value=tty), \
                    patch.object(tool, 'support', side_effect=OSError('secret')), contextlib.redirect_stderr(io.StringIO()) as err:
                self.assertEqual(1, tool.main())
                self.assertNotIn('secret', err.getvalue())
        with patch.object(sys, 'argv', args), patch.object(sys.stdout, 'isatty', return_value=True), \
                patch.object(tool, 'support', return_value=[{'auditId': 1}]), contextlib.redirect_stdout(io.StringIO()) as out:
            # redirect_stdout 아래에서도 TTY 계약 명시
            with patch.object(out, 'isatty', return_value=True):
                self.assertEqual(0, tool.main())
                self.assertIn('auditId', out.getvalue())

    def test_export_cli_and_entrypoint(self):
        args = ['privacy_support.py', '--defaults-file', 'unused', 'export', '--docker', '--retention-days', '731']
        with patch.object(sys, 'argv', args), patch.object(tool, 'export', return_value=2) as export, \
                contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual(0, tool.main())
            self.assertEqual(731, export.call_args.args[2])
            self.assertTrue(export.call_args.args[3])
            self.assertIn('2건', out.getvalue())
        args = ['privacy_support.py', '--defaults-file', '/nonexistent/private.cnf', 'read', '--member', MEMBER,
                '--scope', 'profile', '--ticket', 'SUPPORT-1']
        with patch.object(sys, 'argv', args), patch.object(sys.stdout, 'isatty', return_value=True), \
                contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as error:
            runpy.run_path(str(ROOT / 'scripts/privacy_support.py'), run_name='__main__')
        self.assertEqual(1, error.exception.code)

    def test_cursor_disk_failure_preserves_previous_checkpoint_and_removes_temp(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'cursor'
            path.write_text('1')
            with patch.object(tool.os, 'fsync', side_effect=OSError('disk failure')), self.assertRaises(OSError):
                tool.save_cursor(path, 2)
            self.assertEqual('1', path.read_text())
            self.assertEqual(['cursor'], [p.name for p in path.parent.iterdir()])

    def test_workflow_installs_audit_tool_without_reading_or_overwriting_credentials(self):
        workflow = (ROOT / '.github/workflows/server-deploy.yml').read_text()
        step = workflow.split('      - name: Sync privacy audit tools without changing credentials\n', 1)[1].split('      - name:', 1)[0]
        self.assertIn('scripts/privacy_support.py', step)
        self.assertIn('Privacy-audit-unit-conflict', step)
        self.assertNotIn('privacy-audit.cnf', step)
        self.assertNotIn('enable --now', step)

    def test_cloudformation_separates_retention_and_writer_cannot_delete(self):
        template = json.loads((ROOT / 'deploy/privacy-logs-stack.json').read_text())
        resources = template['Resources']
        self.assertEqual(120, resources['AccessLogs']['Properties']['RetentionInDays'])
        self.assertEqual([400, 731], template['Parameters']['AuditRetentionDays']['AllowedValues'])
        deny = resources['WriterPolicy']['Properties']['PolicyDocument']['Statement'][-1]
        self.assertEqual('Deny', deny['Effect'])
        self.assertIn('logs:DeleteLogGroup', deny['Action'])
        self.assertEqual('breaching', resources['AuditExportAlarm']['Properties']['TreatMissingData'])
        for name in ('AccessLogs', 'AuditLogs'):
            self.assertEqual('Retain', resources[name]['DeletionPolicy'])

    def test_audit_sso_policy_limits_data_reads_and_matches_deployed_alarm(self):
        policy = json.loads((ROOT / 'deploy/privacy-audit-read-sso-policy.json').read_text())
        statements = {row['Sid']: row for row in policy['Statement']}
        allowed = {action for row in policy['Statement'] if row['Effect'] == 'Allow'
                   for action in ([row['Action']] if isinstance(row['Action'], str) else row['Action'])}
        expected = {'logs:DescribeLogGroups', 'logs:DescribeLogStreams', 'logs:FilterLogEvents',
                    'logs:GetLogEvents', 'cloudwatch:DescribeAlarms', 'cloudwatch:DescribeAlarmHistory'}
        self.assertEqual(expected, allowed)
        self.assertEqual(expected | {'sts:GetCallerIdentity'},
                         set(statements['DenyActionsOutsideAuditReadOnly']['NotAction']))
        self.assertEqual('Deny', statements['DenyActionsOutsideAuditReadOnly']['Effect'])
        groups = statements['ReadOnlyPrivacyLogGroups']['Resource']
        self.assertEqual(2, len(groups))
        self.assertEqual(groups, statements['DenyDataReadsOutsidePrivacyLogs']['NotResource'])
        self.assertTrue(all(':logs:ap-northeast-2:<AWS_ACCOUNT_ID>:log-group:/meochuri/prod/' in arn for arn in groups))
        template = json.loads((ROOT / 'deploy/privacy-logs-stack.json').read_text())
        alarm = template['Resources']['AuditExportAlarm']['Properties']['AlarmName']
        resource = statements['ReadPrivacyExportAlarm']['Resource']
        self.assertTrue(resource.endswith(':alarm:' + alarm))
        self.assertEqual(resource, statements['DenyAlarmReadsOutsidePrivacyExport']['NotResource'])

    def test_alarm_email_is_private_and_only_expected_alarm_can_publish(self):
        template = json.loads((ROOT / 'deploy/privacy-logs-stack.json').read_text())
        self.assertTrue(template['Parameters']['AlarmEmail']['NoEcho'])
        resources = template['Resources']
        subscription = resources['PrivacyAlarmSubscription']['Properties']
        self.assertEqual('email', subscription['Protocol'])
        self.assertEqual({'Ref': 'AlarmEmail'}, subscription['Endpoint'])
        statement, = resources['PrivacyAlarmTopicPolicy']['Properties']['PolicyDocument']['Statement']
        self.assertEqual({'Service': 'cloudwatch.amazonaws.com'}, statement['Principal'])
        self.assertEqual('sns:Publish', statement['Action'])
        self.assertEqual({'Ref': 'AWS::AccountId'}, statement['Condition']['StringEquals']['aws:SourceAccount'])
        alarm = resources['AuditExportAlarm']['Properties']
        source = statement['Condition']['ArnEquals']['aws:SourceArn']['Fn::Sub']
        self.assertTrue(source.endswith(':alarm:' + alarm['AlarmName']))
        self.assertEqual(alarm['AlarmActions'], alarm['OKActions'])

        def evaluate(value, parameters):
            if not isinstance(value, dict):
                return value
            if 'Ref' in value:
                return parameters[value['Ref']]
            operator, operands = next(iter(value.items()))
            values = [evaluate(item, parameters) for item in operands]
            return {'Fn::Equals': lambda: values[0] == values[1],
                    'Fn::Not': lambda: not values[0],
                    'Fn::And': lambda: all(values),
                    'Fn::Or': lambda: any(values)}[operator]()

        rule = template['Rules']['OneAlarmDestination']['Assertions'][0]['Assert']
        for topic, email, expected in [('', '', False), ('', 'operator@example.com', True),
                                       ('existing-topic', '', True), ('existing-topic', 'operator@example.com', False)]:
            with self.subTest(topic=topic, email=email):
                self.assertEqual(expected, evaluate(rule, {'AlarmTopicArn': topic, 'AlarmEmail': email}))


if __name__ == '__main__':
    unittest.main()
