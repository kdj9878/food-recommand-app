import base64
import importlib.util
import io
import json
from pathlib import Path
import subprocess
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch
from contextlib import redirect_stdout

DIRECTORY = Path(__file__).resolve().parents[1] / 'load-test'
sys.path.insert(0, str(DIRECTORY))
spec = importlib.util.spec_from_file_location('load_manage', DIRECTORY / 'manage.py')
manage = importlib.util.module_from_spec(spec)
spec.loader.exec_module(manage)


def result_archive(files):
    stream = io.BytesIO()
    with tarfile.open(fileobj=stream, mode='w:gz') as archive:
        for name, value in files.items():
            record = tarfile.TarInfo(name)
            record.size = len(value)
            archive.addfile(record, io.BytesIO(value))
    return stream.getvalue()


class LoadTestManage(unittest.TestCase):
    def test_aws_profile_and_sanitized_failure_boundary(self):
        with patch.object(manage.subprocess, 'run', return_value=subprocess.CompletedProcess([], 0, '{}', '')) as run:
            self.assertEqual(manage.aws('ec2', 'describe-instances'), {})
            self.assertIn('recommend-food-load-test', run.call_args.args[0])
        for stderr, expected in [('secret text (AccessDenied) private details', 'AccessDenied'),
                                 ('secret text', 'SSO 인증 또는 연결 확인 필요')]:
            with patch.object(manage.subprocess, 'run', return_value=subprocess.CompletedProcess([], 1, '', stderr)):
                with self.assertRaises(RuntimeError) as error:
                    manage.aws('ec2', 'describe-instances')
                self.assertIn(expected, str(error.exception))
                self.assertNotIn('secret', str(error.exception))

    def test_prepare_builds_private_cli_runner_for_existing_instance_without_sending_load(self):
        for resume in [False, True]:
            with self.subTest(resume=resume):
                self.prepare_success(resume)

    def prepare_success(self, resume):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            handoff = root / 'handoff'
            handoff.mkdir()
            (handoff / 'instance.json').write_text(json.dumps({'instance_id': 'synthetic-instance', 'security_group_id': 'synthetic-group'}))
            (handoff / 'status.json').write_text(json.dumps({'ecr_image_tag': 'a' * 40}))
            files = {'bundle/testdata.json': json.dumps({'runId': 'b' * 32}).encode(),
                     'tls/ca.crt': b'synthetic-public-ca', 'public-metadata.json': b'{}'}
            frame = b'BLOB_START\n' + base64.encodebytes(result_archive(files)) + b'BLOB_END'
            calls = []
            descriptions = 0
            def aws(service, action, *args):
                nonlocal descriptions
                calls.append((action, args))
                if action == 'describe-instances':
                    descriptions += 1
                    return {'Reservations': [{'Instances': [{'InstanceType': 't3.medium',
                        'State': {'Name': 'stopped' if descriptions == 1 else 'running'},
                        'PublicIpAddress': '127.0.0.1', 'Tags': [{'Key': 'Environment', 'Value': 'load-test'}],
                        'BlockDeviceMappings': [{'Ebs': {'VolumeId': 'synthetic-volume'}}]}]}]}
                if action == 'get-caller-identity': return {'Account': '000000000000'}
                if action == 'describe-instance-information': return {'InstanceInformationList': [{'PingStatus': 'Online'}]}
                if action == 'describe-security-groups':
                    return {'SecurityGroups': [{'Tags': [{'Key': 'Environment', 'Value': 'load-test'}], 'IpPermissions': []}]}
                return {}
            def urlopen(url, **kwargs):
                response = io.BytesIO(b'127.0.0.1\n')
                response.status = 200
                response.headers = {'X-Load-Test-Id': 'b' * 32}
                return response
            work = root / 'work'
            if resume:
                work.mkdir(mode=0o700)
                (work / 'state.json').write_text(json.dumps({'instance_id': 'synthetic-instance',
                    'security_group_id': 'synthetic-group', 'image_tag': 'a' * 40,
                    'volume_ids': ['synthetic-volume'], 'address': '127.0.0.2'}))
            with patch.object(manage, 'HANDOFF', handoff), patch.object(manage, 'aws', side_effect=aws), \
                 patch.object(manage.ssm_run, 'run', side_effect=[b'deployed', frame]) as remote, \
                 patch.object(manage.ssl, 'create_default_context'), \
                 patch.object(manage.urllib.request, 'urlopen', side_effect=urlopen), redirect_stdout(io.StringIO()):
                manage.prepare(work, resume=resume)
            self.assertTrue((work / 'prepared.json').exists())
            self.assertEqual((work / 'testdata.json').stat().st_mode & 0o777, 0o600)
            self.assertEqual(work.stat().st_mode & 0o777, 0o700)
            self.assertEqual(remote.call_count, 2)
            self.assertNotIn('run-k6.sh', remote.call_args_list[0].args[1])
            self.assertEqual('--resume' in remote.call_args_list[0].args[1], resume)
            if resume:
                self.assertEqual(json.loads((work / 'state.json').read_text())['address'], '127.0.0.2')
            permission = json.loads(next(args[-1] for action, args in calls if action == 'authorize-security-group-ingress'))
            self.assertEqual(permission[0]['FromPort'], 443)
            self.assertEqual(permission[0]['IpRanges'][0]['CidrIp'], '127.0.0.1/32')

    def test_prepare_failure_stops_only_test_instance_and_preserves_work_files(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            handoff = root / 'handoff'
            handoff.mkdir()
            (handoff / 'instance.json').write_text(json.dumps({'instance_id': 'synthetic-instance', 'security_group_id': 'synthetic-group'}))
            (handoff / 'status.json').write_text(json.dumps({'ecr_image_tag': 'a' * 40}))
            count = 0
            def instance(_):
                nonlocal count
                count += 1
                return {'State': {'Name': 'stopped' if count == 1 else 'running'}, 'PublicIpAddress': '127.0.0.1',
                        'BlockDeviceMappings': []}
            def aws(service, action, *args):
                if action == 'get-caller-identity': return {'Account': '000000000000'}
                if action == 'describe-instance-information': return {'InstanceInformationList': [{'PingStatus': 'Online'}]}
                if action == 'describe-security-groups':
                    return {'SecurityGroups': [{'Tags': [{'Key': 'Environment', 'Value': 'load-test'}], 'IpPermissions': []}]}
                return {}
            work = root / 'work'
            with patch.object(manage, 'HANDOFF', handoff), patch.object(manage, 'test_instance', side_effect=instance), \
                 patch.object(manage, 'aws', side_effect=aws) as api, \
                 patch.object(manage.ssm_run, 'run', side_effect=RuntimeError('deployment failed')), \
                 redirect_stdout(io.StringIO()), self.assertRaises(RuntimeError):
                manage.prepare(work)
            self.assertTrue((work / 'state.json').exists())
            self.assertFalse((work / 'prepared.json').exists())
            self.assertTrue(any(call.args[1] == 'stop-instances' for call in api.call_args_list))

    def test_frames_validate_contents_and_reject_escape_paths(self):
        payload = result_archive({'metrics.ndjson': b'{}\n'})
        frame = b'prompt\r\nBLOB_START\r\n' + base64.encodebytes(payload) + b'\r\nBLOB_END\r\nprompt'
        self.assertEqual(manage.archive_payload(frame), payload)
        for name in ['../bad', '/bad']:
            bad = result_archive({name: b'bad'})
            with self.assertRaises(RuntimeError):
                manage.archive_payload(b'BLOB_START\n' + base64.encodebytes(bad) + b'BLOB_END')
        with self.assertRaises(RuntimeError):
            manage.archive_payload(b'no response')

    def test_test_resource_guard_refuses_production_and_private_files_are_preserved(self):
        for instance in [{'InstanceType': 't3.medium', 'Tags': []},
                         {'InstanceType': 't3.large', 'Tags': [{'Key': 'Environment', 'Value': 'load-test'}]}]:
            with patch.object(manage, 'aws', return_value={'Reservations': [{'Instances': [instance]}]}), self.assertRaises(ValueError):
                manage.test_instance('synthetic-test-id')
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'private.json'
            manage.write_new(path, b'preserve')
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
            with self.assertRaises(FileExistsError):
                manage.write_new(path, b'changed')
            self.assertEqual(path.read_bytes(), b'preserve')

    def test_runner_uses_pinned_image_and_ca_without_disabling_tls(self):
        with tempfile.TemporaryDirectory() as directory:
            work = Path(directory)
            manage.write_runner(work, '127.0.0.1')
            path = work / 'run-k6.sh'
            subprocess.run(['bash', '-n', str(path)], check=True)
            text = path.read_text()
            self.assertIn('SSL_CERT_FILE=/tls/ca.crt', text)
            self.assertIn(manage.K6, text)
            self.assertNotIn('insecure-skip-tls-verify', text)
            self.assertNotIn('backend-auth.env', text)

    def test_finish_validates_recovered_files_then_only_deletes_tagged_test_resources(self):
        with tempfile.TemporaryDirectory() as directory:
            work = Path(directory)
            (work / 'state.json').write_text(json.dumps({'instance_id': 'synthetic-instance',
                'security_group_id': 'synthetic-group', 'volume_ids': ['synthetic-volume']}))
            payload = result_archive({name: b'{}\n' for name in ['metrics.ndjson', 'database.tsv',
                'containers.json', 'public-metadata.json', 'monitor.stderr']})
            (work / 'server-results.tar.gz').write_bytes(payload)
            instance = {'InstanceType': 't3.medium', 'Tags': [{'Key': 'Environment', 'Value': 'load-test'}],
                        'State': {'Name': 'running'}}
            calls = []
            def aws(service, action, *args):
                calls.append((service, action))
                if action == 'describe-instances':
                    return {'Reservations': [{'Instances': [instance]}]}
                if action == 'describe-volumes':
                    return {'Volumes': []}
                if action == 'describe-security-groups':
                    return {'SecurityGroups': [{'Tags': [{'Key': 'Environment', 'Value': 'load-test'}]}]}
                return {}
            with patch.object(manage, 'aws', side_effect=aws), redirect_stdout(io.StringIO()):
                manage.finish(work)
                count = len(calls)
                manage.finish(work)
                self.assertEqual(len(calls), count)
            self.assertIn(('ec2', 'terminate-instances'), calls)
            self.assertIn(('ec2', 'delete-security-group'), calls)
            self.assertTrue((work / 'finished.json').exists())

    def test_finish_does_not_terminate_when_results_are_incomplete(self):
        with tempfile.TemporaryDirectory() as directory:
            work = Path(directory)
            (work / 'state.json').write_text(json.dumps({'instance_id': 'synthetic-instance'}))
            (work / 'server-results.tar.gz').write_bytes(result_archive({'metrics.ndjson': b''}))
            with patch.object(manage, 'test_instance', return_value={'State': {'Name': 'running'}}), \
                 patch.object(manage, 'aws') as aws, self.assertRaises(RuntimeError):
                manage.finish(work)
            aws.assert_not_called()


if __name__ == '__main__':
    unittest.main()
