import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('load_stack', ROOT / 'deploy/load-test-stack.py')
stack = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stack)


class LoadTestStack(unittest.TestCase):
    def test_history_input_and_deployment_count_guard(self):
        with self.assertRaises(ValueError):
            stack.history_sql({'members': []})
        with self.assertRaises(ValueError):
            stack.history_sql({'members': [{'memberId': 'invalid'}]})
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            (root / 'bundle').mkdir()
            (root / 'bundle/fixtures.sql').write_text('synthetic fixture')
            (root / 'bundle/testdata.json').write_text(json.dumps({'members': [
                {'memberId': '00000000-0000-4000-8000-000000000001'}]}))
            for count in ['100000', '0']:
                with patch.object(stack, 'command', side_effect=['password', '', '', '', '', count]) as command, \
                     patch('builtins.print'):
                    if count == '100000':
                        stack.deploy(root, 'synthetic-registry')
                    else:
                        with self.assertRaisesRegex(RuntimeError, 'count mismatch'):
                            stack.deploy(root, 'synthetic-registry')
                    self.assertEqual(command.call_args_list[1].kwargs['input'], 'password')
                    self.assertIn('WITH load_digits', command.call_args_list[-1].kwargs['input'])

    def test_new_stack_uses_isolated_keys_limits_tls_and_disabled_jobs(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary) / 'runtime'
            stack.configure(root, '127.0.0.1', '000000000000.dkr.ecr.ap-northeast-2.amazonaws.com',
                            'test-version', ROOT / 'scripts/prepare_search_load_test.py')
            config = json.loads((root / 'compose.json').read_text())
            services = config['services']
            self.assertEqual(services['backend']['mem_limit'], '1g')
            self.assertEqual(services['mysql']['mem_limit'], '1g')
            self.assertEqual(services['redis']['mem_limit'], '256m')
            self.assertEqual(services['backend']['ports'], ['127.0.0.1:8080:8080'])
            self.assertNotIn('ports', services['mysql'])
            self.assertNotIn('ports', services['redis'])
            self.assertEqual(services['nginx']['ports'], ['443:443'])
            self.assertEqual(services['backend']['environment']['SPRING_PROFILES_ACTIVE'], 'prod')
            env = dict(line.split('=', 1) for line in (root / 'backend.env').read_text().splitlines())
            for name in ['APPLE_CLIENT_ID', 'APPLE_TEAM_ID', 'APPLE_KEY_ID', 'APPLE_PRIVATE_KEY']:
                self.assertTrue(env[name])
            pem = '-----BEGIN PRIVATE KEY-----\n' + env['APPLE_PRIVATE_KEY'] + '\n-----END PRIVATE KEY-----\n'
            stack.command('openssl', 'pkey', '-check', '-noout', input=pem)
            stack.command('docker', 'compose', '-f', str(root / 'compose.json'), 'config', '--quiet')
            self.assertEqual((root / 'batch.env').read_text().count('_ENABLED=false'), 10)
            run_id = json.loads((root / 'bundle/testdata.json').read_text())['runId']
            self.assertIn(run_id, (root / 'nginx.conf').read_text())
            self.assertIn('ssl_protocols TLSv1.2 TLSv1.3', (root / 'nginx.conf').read_text())
            stack.command('openssl', 'verify', '-CAfile', str(root / 'tls/ca.crt'), str(root / 'tls/server.crt'))
            for name in ['backend.env', 'batch.env', 'mysql.env', 'redis.env', 'tls/server.key', 'tls/ca.key']:
                self.assertEqual((root / name).stat().st_mode & 0o777, 0o600)
            before = (root / 'backend.env').read_bytes()
            with self.assertRaises(FileExistsError):
                stack.configure(root, '127.0.0.1', '000000000000.dkr.ecr.ap-northeast-2.amazonaws.com',
                                'test-version', ROOT / 'scripts/prepare_search_load_test.py')
            self.assertEqual((root / 'backend.env').read_bytes(), before)

    def test_bad_target_and_failed_external_command_are_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary) / 'runtime'
            with self.assertRaises(ValueError):
                stack.configure(root, 'invalid', 'invalid', 'x', ROOT / 'scripts/prepare_search_load_test.py')
            with self.assertRaises(ValueError):
                stack.configure(root, '127.0.0.1', 'invalid', 'x', ROOT / 'scripts/prepare_search_load_test.py')
            self.assertFalse(root.exists())
        with self.assertRaises(RuntimeError):
            stack.command('false')

    def test_resume_adds_only_missing_sso_and_preserves_keys_and_original_certificate(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary) / 'runtime'
            stack.configure(root, '127.0.0.1', '000000000000.dkr.ecr.ap-northeast-2.amazonaws.com',
                            'test-version', ROOT / 'scripts/prepare_search_load_test.py')
            for name in ['backend.env', 'batch.env']:
                path = root / name
                path.write_text(''.join(line + '\n' for line in path.read_text().splitlines()
                                        if not line.startswith('APPLE_CLIENT_ID=') and not line.startswith('APPLE_TEAM_ID=')
                                        and not line.startswith('APPLE_KEY_ID=') and not line.startswith('APPLE_PRIVATE_KEY=')))
            original = {name: (root / name).read_bytes() for name in
                        ['backend.env', 'batch.env', 'bundle/backend-auth.env', 'bundle/testdata.json',
                         'tls/ca.key', 'tls/server.key', 'tls/server.crt']}
            stack.resume_configuration(root, '127.0.0.2', 'test-version')
            for name, content in original.items():
                if name.endswith('.env') and name in ['backend.env', 'batch.env']:
                    self.assertTrue((root / name).read_bytes().startswith(content))
                else:
                    self.assertEqual((root / name).read_bytes(), content)
            updated = (root / 'backend.env').read_bytes()
            stack.resume_configuration(root, '127.0.0.2', 'test-version')
            self.assertEqual((root / 'backend.env').read_bytes(), updated)
            stack.command('openssl', 'verify', '-verify_ip', '127.0.0.2', '-CAfile', str(root / 'tls/ca.crt'),
                          str(root / 'tls/server-127.0.0.2.crt'))
            with self.assertRaisesRegex(ValueError, 'identity mismatch'):
                stack.resume_configuration(root, '127.0.0.2', 'wrong-version')
            path = root / 'batch.env'
            path.write_text(path.read_text().replace('APPLE_TEAM_ID=LOADTEST00\n', ''))
            with self.assertRaisesRegex(ValueError, 'Partial existing SSO'):
                stack.resume_configuration(root, '127.0.0.2', 'test-version')
            data_path = root / 'bundle/testdata.json'
            data = json.loads(data_path.read_text())
            data['expiresAt'] = 0
            data_path.write_text(json.dumps(data))
            with self.assertRaisesRegex(ValueError, 'tokens expired'):
                stack.resume_configuration(root, '127.0.0.2', 'test-version')

    def test_resume_deployment_does_not_duplicate_existing_data_and_rejects_partial_state(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            (root / 'bundle').mkdir()
            (root / 'bundle/fixtures.sql').write_text('fixture-insert')
            (root / 'bundle/testdata.json').write_text(json.dumps({'members': [
                {'memberId': '00000000-0000-4000-8000-000000000001'}],
                'issuedAt': 1795651200,
                'withdrawnMember': {'memberId': '00000000-0000-4000-8000-000000000002'}}))
            for member_count, session_count, success in [('0\tNULL', '0', True), ('2\t2', '100000', True),
                                                        ('1\t1', '0', False), ('2\t2', '10', False)]:
                calls = []
                def command(*args, input=None):
                    calls.append(input)
                    if input and 'COUNT(*),SUM' in input: return member_count
                    if input == 'SELECT COUNT(*) FROM food_search_sessions;': return session_count
                    if input and 'WITH load_digits' in input: return 'count\n100000'
                    return ''
                with patch.object(stack, 'command', side_effect=command), patch('builtins.print'):
                    if success:
                        stack.deploy(root, 'synthetic-registry', resume=True)
                    else:
                        with self.assertRaises(RuntimeError):
                            stack.deploy(root, 'synthetic-registry', resume=True)
                if member_count == '2\t2': self.assertNotIn('fixture-insert', calls)


if __name__ == '__main__':
    unittest.main()
