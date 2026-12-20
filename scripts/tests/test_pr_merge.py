"""필수 CI 누락·실패 및 본문 수정 후 오래된 CI 성공으로 병합하는 경로를 차단한다."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

from test_pr_body import ROOT, valid_body


class MergeGateTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.folder = Path(self.temp.name)
        self.log = self.folder / 'commands.jsonl'
        gh = self.folder / 'gh'
        gh.write_text('''#!/usr/bin/env python3
import json, os, pathlib, sys
args = sys.argv[1:]
log = pathlib.Path(os.environ['FAKE_GH_LOG'])
with log.open('a') as stream:
    stream.write(json.dumps(args) + '\\n')
if args[:2] == ['auth', 'status']:
    pass
elif args[:2] == ['pr', 'view']:
    field = args[args.index('--json') + 1]
    if field == 'body':
        seen = sum(json.loads(line)[:2] == ['pr', 'view'] and 'body' in json.loads(line) for line in log.read_text().splitlines())
        body = pathlib.Path(os.environ['FAKE_BODY']).read_text()
        if os.environ.get('FAKE_INVALID') == 'always' or (os.environ.get('FAKE_INVALID') == 'after-confirmation' and seen > 1):
            body = '템플릿 없는 본문'
        print(json.dumps({'body': body}))
    else:
        print({'baseRefName':'main', 'state':'OPEN', 'isDraft':'false', 'headRefOid':'head-sha'}[field])
elif args[:2] == ['pr', 'checks']:
    if '--json' in args:
        print(os.environ['FAKE_CHECKS'])
elif args[:2] == ['pr', 'merge']:
    pass
else:
    sys.exit('unexpected gh command: ' + str(args))
''')
        gh.chmod(0o755)
        body = self.folder / 'body.md'
        body.write_text(valid_body())
        self.env = {**os.environ, 'PATH': str(self.folder) + os.pathsep + os.environ['PATH'],
                    'FAKE_GH_LOG': str(self.log), 'FAKE_BODY': str(body),
                    'FAKE_CHECKS': json.dumps([{'name': name, 'bucket': 'pass'} for name in
                                               ('Verify server modules', 'Validate PR body')])}

    def run_merge(self):
        result = subprocess.run(['sh', str(ROOT / 'scripts/merge-pr.sh'), '73'],
                                env=self.env, input='yes\n', text=True, capture_output=True)
        calls = [json.loads(line) for line in self.log.read_text().splitlines()]
        merged = any(call[:2] == ['pr', 'merge'] for call in calls)
        return result, merged, calls

    def test_valid_ci_and_live_body_allow_merge_with_head_lease(self):
        result, merged, calls = self.run_merge()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertTrue(merged)
        self.assertEqual(calls[-1][-2:], ['--match-head-commit', 'head-sha'])

    def test_missing_failed_pending_or_skipped_required_check_blocks_merge(self):
        for checks in ([], [{'name':'Verify server modules', 'bucket':'pass'}],
                       *[[{'name':'Verify server modules', 'bucket':'pass'},
                          {'name':'Validate PR body', 'bucket': bucket}]
                         for bucket in ('fail', 'pending', 'skipping')]):
            with self.subTest(checks=checks):
                self.log.unlink(missing_ok=True)
                self.env['FAKE_CHECKS'] = json.dumps(checks)
                result, merged, _ = self.run_merge()
                self.assertNotEqual(result.returncode, 0)
                self.assertFalse(merged)

    def test_old_ci_success_cannot_hide_invalid_or_edited_body(self):
        for mode in ('always', 'after-confirmation'):
            with self.subTest(mode=mode):
                self.log.unlink(missing_ok=True)
                self.env['FAKE_INVALID'] = mode
                result, merged, _ = self.run_merge()
                self.assertNotEqual(result.returncode, 0)
                self.assertFalse(merged)


if __name__ == '__main__':
    unittest.main()
