#!/usr/bin/env sh
set -eu

if [ "$#" -ne 1 ]; then
  echo "Usage: $0 <pull-request-number-or-url>" >&2
  exit 2
fi

if ! command -v gh >/dev/null 2>&1; then
  echo "GitHub CLI (gh) is required. Install it and run 'gh auth login'." >&2
  exit 1
fi

if ! gh auth status >/dev/null 2>&1; then
  echo "GitHub CLI is not authenticated. Run 'gh auth login'." >&2
  exit 1
fi

PR_REF=$1
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
BASE_REF=$(gh pr view "$PR_REF" --json baseRefName --jq '.baseRefName')
STATE=$(gh pr view "$PR_REF" --json state --jq '.state')
IS_DRAFT=$(gh pr view "$PR_REF" --json isDraft --jq '.isDraft')
HEAD_SHA=$(gh pr view "$PR_REF" --json headRefOid --jq '.headRefOid')

if [ "$BASE_REF" != "main" ]; then
  echo "Refusing to merge: PR base branch is '$BASE_REF', not 'main'." >&2
  exit 1
fi

if [ "$STATE" != "OPEN" ]; then
  echo "Refusing to merge: PR state is '$STATE', not 'OPEN'." >&2
  exit 1
fi

if [ "$IS_DRAFT" = "true" ]; then
  echo "Refusing to merge: draft PRs cannot be merged." >&2
  exit 1
fi

echo "Waiting for all PR checks to complete successfully..."
gh pr checks "$PR_REF" --watch --fail-fast

gh pr checks "$PR_REF" --json name,bucket | python3 -c '
import json, sys
checks = json.load(sys.stdin)
for name in ("Verify server modules", "Validate PR body"):
    found = [check for check in checks if check["name"] == name]
    if not found or any(check["bucket"] != "pass" for check in found):
        sys.exit("Refusing to merge: required check missing or unsuccessful: " + name)
'

# 본문 수정은 head SHA를 바꾸지 않으므로 이전 CI 성공과 별개로 최신 본문을 검사한다.
python3 "$SCRIPT_DIR/check_pr_body.py" --pr "$PR_REF"

VERIFIED_HEAD_SHA=$(gh pr view "$PR_REF" --json headRefOid --jq '.headRefOid')
if [ "$HEAD_SHA" != "$VERIFIED_HEAD_SHA" ]; then
  echo "Refusing to merge: the PR head changed while checks were running." >&2
  echo "Run the command again to verify the new commit." >&2
  exit 1
fi

printf "Merge PR %s at commit %s into main? [y/N] " "$PR_REF" "$VERIFIED_HEAD_SHA"
read -r ANSWER
case "$ANSWER" in
  y|Y|yes|YES)
    ;;
  *)
    echo "Merge cancelled."
    exit 1
    ;;
esac

# 확인 대기 중의 본문 변경도 검사하고, 커밋 변경은 GitHub의 SHA 일치 조건으로 거부한다.
python3 "$SCRIPT_DIR/check_pr_body.py" --pr "$PR_REF"
gh pr merge "$PR_REF" --merge --match-head-commit "$VERIFIED_HEAD_SHA"

