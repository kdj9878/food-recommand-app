"""AWS 요청·실제 대기 없이 배포 완료 판정과 workflow 연결 검증."""
import contextlib
import importlib.util
import io
import json
from pathlib import Path
import runpy
import subprocess
import sys
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('wait_ssm_command', ROOT / 'scripts/wait_ssm_command.py')
ssm = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ssm)


def response(status, code=0, **fields):
    return subprocess.CompletedProcess([], 0, json.dumps(dict(Status=status, ResponseCode=code, **fields)), '')


class SsmCommandTests(unittest.TestCase):
    def setUp(self):
        self.now = 0
        self.output = io.StringIO()
        self.runner = self.enterContext(patch.object(ssm.subprocess, 'run'))
        self.enterContext(patch.object(ssm.time, 'monotonic', side_effect=lambda: self.now))
        self.sleep = self.enterContext(patch.object(ssm.time, 'sleep', side_effect=self.advance))
        self.enterContext(contextlib.redirect_stdout(self.output))

    def advance(self, seconds):
        self.now += seconds

    def wait(self, **kwargs):
        return ssm.wait('test-command', 'test-instance', **kwargs)

    def test_waits_past_old_waiter_limit_and_accepts_only_success(self):
        self.runner.side_effect = [response('Pending'), response('Delayed'), response('Cancelling'),
                                   *[response('InProgress') for _ in range(20)], response('Success')]
        self.assertEqual(self.wait(), 0)
        self.assertEqual(self.now, 115)
        for call in self.runner.call_args_list:
            command = call.args[0]
            self.assertEqual(command[:3], ['aws', 'ssm', 'get-command-invocation'])
            self.assertIn('--command-id', command)
            self.assertIn('--instance-id', command)
            self.assertNotIn('send-command', command)
            self.assertNotIn('cancel-command', command)
            self.assertLessEqual(call.kwargs['timeout'], 20)
            self.assertEqual(call.kwargs['env']['AWS_MAX_ATTEMPTS'], '1')
        self.assertEqual(self.output.getvalue().count('SSM 명령 상태: InProgress'), 1)

    def test_server_failure_returns_one_and_preserves_output_and_error(self):
        for state in ('Failed', 'Cancelled', 'TimedOut'):
            with self.subTest(state=state):
                self.runner.reset_mock()
                self.runner.return_value = response(state, 1, Output='마이그레이션 실패\n세부 내용', Error='원문 불일치')
                self.assertEqual(self.wait(), 1)
                self.runner.assert_called_once()
                result = json.loads(self.output.getvalue().splitlines()[-1])
                self.assertEqual(result['Status'], state)
                self.assertEqual(result['Output'], '마이그레이션 실패\n세부 내용')
                self.assertEqual(result['Error'], '원문 불일치')

    def test_deadline_is_unknown_and_never_resends_or_cancels(self):
        self.runner.return_value = response('InProgress', -1)
        self.assertEqual(self.wait(timeout_seconds=12), 2)
        self.assertEqual(self.now, 12)
        self.assertEqual(self.runner.call_count, 3)
        self.assertEqual([c.kwargs['timeout'] for c in self.runner.call_args_list], [12, 7, 2])
        self.assertIn('완료 대기 상한 초과', self.output.getvalue())
        self.assertIn('서버 최종 상태 확인 전 재배포하지 마세요', self.output.getvalue())

    def test_eventual_consistency_is_retried_until_visible(self):
        self.runner.side_effect = [subprocess.CompletedProcess([], 254, '',
            'An error occurred (InvocationDoesNotExist) when calling the GetCommandInvocation operation'), response('Success')]
        self.assertEqual(self.wait(), 0)
        self.assertEqual(self.now, 5)

    def test_missing_invocation_and_slow_queries_are_bounded(self):
        for result in (subprocess.CompletedProcess([], 254, '', 'An error occurred (InvocationDoesNotExist)'),
                       subprocess.TimeoutExpired('aws', 3)):
            with self.subTest(result=type(result).__name__):
                self.now = 0
                self.runner.side_effect = result if isinstance(result, Exception) else None
                self.runner.return_value = result
                self.assertEqual(self.wait(timeout_seconds=3), 2)
                self.assertEqual(self.now, 3)

    def test_query_consuming_deadline_stops_without_another_sleep(self):
        def slow_query(*args, **kwargs):
            self.advance(kwargs['timeout'])
            return response('InProgress', -1)
        self.runner.side_effect = slow_query
        self.assertEqual(self.wait(timeout_seconds=3), 2)
        self.runner.assert_called_once()
        self.sleep.assert_not_called()

    def test_permission_and_auth_errors_stop_without_logging_identifiers_or_credentials(self):
        for error in ('An error occurred (AccessDeniedException): private-credential', 'expired private-credential'):
            with self.subTest(error=error):
                self.runner.reset_mock()
                self.runner.return_value = subprocess.CompletedProcess([], 254, 'private-credential', error)
                self.assertEqual(self.wait(), 2)
                self.runner.assert_called_once()
                self.assertNotIn('private-credential', self.output.getvalue())
        self.assertIn('AccessDeniedException', self.output.getvalue())

    def test_bad_responses_are_unknown_and_not_success(self):
        for raw in ('not-json', '[]', '{}', '{"Status":[]}', '{"Status":"Unknown"}',
                    '{"Status":"Success"}', '{"Status":"Success","ResponseCode":true}',
                    '{"Status":"Success","ResponseCode":1}'):
            with self.subTest(raw=raw):
                self.runner.return_value = subprocess.CompletedProcess([], 0, raw, '')
                self.assertEqual(self.wait(), 2)

    def test_missing_cli_is_unknown_and_invalid_limits_do_not_query(self):
        self.runner.side_effect = FileNotFoundError('private-path')
        self.assertEqual(self.wait(), 2)
        self.assertNotIn('private-path', self.output.getvalue())
        self.runner.reset_mock()
        for limits in ({'timeout_seconds': 0}, {'poll_seconds': 0}, {'timeout_seconds': -1}):
            with self.assertRaises(ValueError):
                self.wait(**limits)
        self.runner.assert_not_called()

    def test_cli_defaults_limit_validation_and_entrypoint(self):
        arguments = ['wait_ssm_command.py', '--command-id', 'test-command', '--instance-id', 'test-instance']
        with patch.object(sys, 'argv', arguments), patch.object(ssm, 'wait', return_value=2) as wait:
            self.assertEqual(ssm.main(), 2)
            wait.assert_called_once_with('test-command', 'test-instance', 1200)
        with patch.object(sys, 'argv', arguments + ['--timeout-seconds', '0']), contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit) as error:
                ssm.main()
            self.assertEqual(error.exception.code, 2)
        self.runner.return_value = response('Success')
        with patch.object(sys, 'argv', arguments), self.assertRaises(SystemExit) as error:
            runpy.run_path(str(ROOT / 'scripts/wait_ssm_command.py'), run_name='__main__')
        self.assertEqual(error.exception.code, 0)

    def test_all_deploy_workflow_callers_use_shared_waiter(self):
        workflow = (ROOT / '.github/workflows/server-deploy.yml').read_text()
        callers = [step for step in workflow.split('\n      - ')
                   if 'aws ssm send-command' in step]
        self.assertTrue(callers)
        for step in callers:
            with self.subTest(step=step.splitlines()[0]):
                self.assertEqual(step.count('python3 scripts/wait_ssm_command.py'),
                                 step.count('aws ssm send-command'))
                self.assertIn('--command-id "$command_id"', step)
                self.assertIn('--instance-id "$EC2_INSTANCE_ID"', step)
        self.assertNotIn('aws ssm wait command-executed', workflow)
        self.assertNotIn('ssm list-commands', workflow)
