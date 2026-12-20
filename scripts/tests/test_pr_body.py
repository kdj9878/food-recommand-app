"""PR #73 형태의 누락, 템플릿 빈 껍데기와 위장된 섹션을 거부한다."""
import importlib.util
from contextlib import redirect_stderr, redirect_stdout
from io import StringIO
import json
from pathlib import Path
import re
import subprocess
import sys
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('check_pr_body', ROOT / 'scripts/check_pr_body.py')
checker = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(checker)
TEMPLATE = (ROOT / '.github/pull_request_template.md').read_text()


def valid_body():
    return '\n\n'.join('## ' + name + '\n\n' + text + '\n\n해당 사항 없음. 확인 근거 미확인.'
                       for name, text in checker.sections(TEMPLATE))


class PrBodyTests(unittest.TestCase):
    def test_complete_body_keeps_unconfirmed_boxes_unchecked(self):
        checker.validate(valid_body(), TEMPLATE)
        checker.validate(valid_body().replace('[ ]', '[x]'), TEMPLATE)

    def test_rejects_missing_duplicate_reordered_empty_and_hidden_sections(self):
        body = valid_body()
        first = body.index('## 주요 변경 사항')
        cases = [
            '이유와 변경 후 동작, 검증만 자유 형식으로 요약한 PR #73 본문',
            TEMPLATE,
            body[first:],
            body + '\n## 변경 목적\n중복',
            body.replace('## 변경 목적', '## 임시').replace('## 주요 변경 사항', '## 변경 목적') + '\n## 주요 변경 사항\n변경',
            body.replace('## 변경 목적', '<!-- ## 변경 목적 -->'),
            '<!-- unclosed comment\n' + body,
            body.replace('## 변경 목적', '```\n## 변경 목적\n```'),
            body.replace('- [ ] Flutter 앱', ''),
            body.replace('- [ ] Flutter 앱', '- Flutter 앱'),
            re.sub(r'## UI 변경.*?(?=## 관련 이슈 및 문서)', '## UI 변경\n\n', body, flags=re.S),
        ]
        for value in cases:
            with self.subTest(body=value[:70]), self.assertRaises(ValueError):
                checker.validate(value, TEMPLATE)

    def test_comments_fences_extra_sections_and_crlf(self):
        body = valid_body() + '\n<!-- ## 변경 목적 -->\n~~~markdown\n```\n## 변경 목적\n~~~\n## 추가된 음식\n없음'
        checker.validate(body.replace('\n', '\r\n'), TEMPLATE)

    def test_missing_or_invalid_template_fails_closed(self):
        for template in ('', '## 중복\n## 중복'):
            with self.assertRaises(ValueError):
                checker.validate(valid_body(), template)
        result = subprocess.run([sys.executable, str(ROOT / 'scripts/check_pr_body.py'),
                                 '--template', '/nonexistent/pr-template.md'],
                                input=valid_body(), text=True, capture_output=True)
        self.assertNotEqual(result.returncode, 0)

    def test_cli_reads_stdin_and_returns_nonzero_for_invalid_body(self):
        for body, code in ((valid_body(), 0), ('자유 형식 요약', 1)):
            result = subprocess.run([sys.executable, str(ROOT / 'scripts/check_pr_body.py')],
                                    input=body, text=True, capture_output=True)
            self.assertEqual(result.returncode, code, result.stderr)

    def test_live_pr_lookup_fails_closed_on_api_errors_or_invalid_responses(self):
        cases = [(json.dumps({'body': valid_body()}), 0),
                 (json.dumps({'body': '본문 누락'}), 1), ('not-json', 1), ('{}', 1),
                 ('{"body": null}', 1), ('[]', 1)]
        with patch.object(sys, 'argv', ['check_pr_body.py', '--pr', '73']), redirect_stdout(StringIO()), redirect_stderr(StringIO()):
            for response, code in cases:
                with self.subTest(response=response[:30]), patch.object(checker.subprocess, 'run') as run:
                    run.return_value.stdout = response
                    self.assertEqual(checker.main(), code)
                    self.assertEqual(run.call_args.args[0], ['gh', 'pr', 'view', '73', '--json', 'body'])
            with patch.object(checker.subprocess, 'run', side_effect=subprocess.CalledProcessError(1, 'gh')):
                self.assertEqual(checker.main(), 1)


if __name__ == '__main__':
    unittest.main()
