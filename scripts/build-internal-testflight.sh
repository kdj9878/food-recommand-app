#!/bin/bash
set -euo pipefail

# 운영 환경을 유지하는 내부 전용 Archive와 IPA 생성. 업로드는 별도 수동 단계.
if [[ "${1:-}" == "--help" ]]; then
  echo "Usage: bash scripts/build-internal-testflight.sh <build-number>"
  exit 0
fi
if [[ $# -ne 1 || ! "$1" =~ ^[1-9][0-9]*$ ]]; then
  echo "A positive, unused App Store Connect build number is required." >&2
  exit 2
fi

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$project_root"

flutter build ipa --release \
  --build-number="$1" \
  --dart-define=ENABLE_INTERNAL_CRASH_TEST=true \
  --dart-define=ENABLE_CRASHLYTICS_TEST=false \
  --export-options-plist=ios/ExportOptions-InternalTestFlight.plist

echo "Internal-only IPA exported. Upload separately; assign only to your internal test group."
