#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(dirname "$SCRIPT_DIR")

echo "[1/3] Verifying common module"
"$PROJECT_DIR/backend/gradlew" -p "$PROJECT_DIR/common-module" \
  check javadoc --no-daemon

echo "[2/3] Verifying backend"
"$PROJECT_DIR/backend/gradlew" -p "$PROJECT_DIR/backend" \
  test javadoc --no-daemon

echo "[3/3] Verifying batch"
"$PROJECT_DIR/batch/gradlew" -p "$PROJECT_DIR/batch" \
  test javadoc --no-daemon

echo "Server module verification completed"
