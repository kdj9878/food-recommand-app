#!/usr/bin/env python3
"""PR 템플릿 구조를 검사한다. 체크 표시의 사실 여부는 작성자가 확인한다."""
import argparse
import collections
import json
from pathlib import Path
import re
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]


def sections(markdown):
    """주석과 코드 블록을 제외한 실제 H2 섹션을 순서대로 반환한다."""
    markdown = re.sub(r'<!--(?:.*?-->|.*\Z)', '', markdown, flags=re.S)
    result = []
    fence = None
    for line in markdown.splitlines():
        marker = re.match(r'^\s{0,3}(`{3,}|~{3,})', line)
        if marker:
            token = marker[1]
            if fence is None:
                fence = token
            elif token[0] == fence[0] and len(token) >= len(fence) and not line[marker.end():].strip():
                fence = None
            continue
        if fence:
            continue
        heading = re.fullmatch(r'##\s+(.+?)\s*', line)
        if heading:
            result.append((heading[1], []))
        elif result:
            result[-1][1].append(line)
    return [(name, '\n'.join(lines)) for name, lines in result]


def checkboxes(text):
    return collections.Counter(re.findall(r'^\s*- \[[ xX]\] (.+?)\s*$', text, re.M))


def validate(body, template):
    """필수 섹션의 중복·누락·순서, 체크 항목과 빈 설명을 검사한다."""
    if not isinstance(body, str):
        raise ValueError('PR 본문은 문자열이어야 합니다.')
    required = sections(template)
    actual = sections(body)
    if not required or len({name for name, _ in required}) != len(required):
        raise ValueError('PR 템플릿에 고유한 H2 섹션이 필요합니다.')
    names = [name for name, _ in actual]
    expected = [name for name, _ in required]
    if any(names.count(name) != 1 for name in expected):
        raise ValueError('PR 필수 섹션 누락 또는 중복: ' + ', '.join(name for name in expected if names.count(name) != 1))
    if [name for name in names if name in expected] != expected:
        raise ValueError('PR 필수 섹션 순서가 템플릿과 다릅니다.')
    content = dict(actual)
    for name, text in required:
        missing = checkboxes(text) - checkboxes(content[name])
        if missing:
            raise ValueError(f'PR 체크 항목 누락 ({name}): ' + ', '.join(missing))
        if not checkboxes(text):
            meaningful = re.sub(r'^\s*[-*]\s*(?:Closes\s*#\s*|[^\n]*:\s*)?$', '', content[name], flags=re.M)
            if not meaningful.strip():
                raise ValueError(f'PR 설명이 비어 있습니다: {name}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--template', type=Path, default=ROOT / '.github/pull_request_template.md')
    parser.add_argument('--pr', help='GitHub CLI로 최신 본문을 조회할 PR 번호 또는 URL')
    args = parser.parse_args()
    try:
        body = (json.loads(subprocess.run(['gh', 'pr', 'view', args.pr, '--json', 'body'],
                                         check=True, capture_output=True, text=True).stdout)['body']
                if args.pr else sys.stdin.read())
        validate(body, args.template.read_text())
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError) as error:
        print(f'PR 본문 검사 실패: {error}', file=sys.stderr)
        return 1
    print('PR 본문 템플릿 검사 통과')
    return 0


if __name__ == '__main__':
    sys.exit(main())
