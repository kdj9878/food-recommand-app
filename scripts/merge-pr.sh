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

CHECK_BUCKETS=$(
  gh pr checks "$PR_REF" --json name,bucket \
    --jq '.[] | select(.name == "Verify server modules") | .bucket'
)

if [ -z "$CHECK_BUCKETS" ]; then
  echo "Refusing to merge: 'Verify server modules' check was not found." >&2
  exit 1
fi

if printf '%s\n' "$CHECK_BUCKETS" | grep -qv '^pass$'; then
  echo "Refusing to merge: 'Verify server modules' did not pass." >&2
  exit 1
fi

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

gh pr merge "$PR_REF" --merge --match-head-commit "$VERIFIED_HEAD_SHA"

