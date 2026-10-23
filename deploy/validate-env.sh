#!/usr/bin/env sh
set -eu

if [ "$#" -ne 2 ]; then
  echo "usage: $0 <backend-env-file> <batch-env-file>" >&2
  exit 2
fi

BACKEND_ENV=$1
BATCH_ENV=$2

fail() {
  echo "deployment environment validation failed: $1" >&2
  exit 1
}

read_value() {
  file=$1
  key=$2

  awk -v expected_key="$key" '
    /^[[:space:]]*#/ || /^[[:space:]]*$/ { next }
    {
      separator = index($0, "=")
      if (separator == 0) { next }
      current_key = substr($0, 1, separator - 1)
      if (current_key == expected_key) {
        count++
        value = substr($0, separator + 1)
      }
    }
    END {
      if (count == 1) {
        print value
        exit 0
      }
      exit count == 0 ? 1 : 2
    }
  ' "$file"
}

require_value() {
  file=$1
  key=$2
  label=$3

  if value=$(read_value "$file" "$key"); then
    :
  else
    status=$?
    if [ "$status" -eq 2 ]; then
      fail "$label contains duplicate $key entries"
    fi
    fail "$label is missing $key"
  fi

  case "$value" in
    ""|*"<"*">"*) fail "$label has no configured value for $key" ;;
  esac

  printf '%s' "$value"
}

[ -s "$BACKEND_ENV" ] || fail "backend env file is missing or empty"
[ -s "$BATCH_ENV" ] || fail "batch env file is missing or empty"

image_origin=$(require_value "$BACKEND_ENV" FOOD_IMAGES_BASE_URL backend.env)
# 현재 배포 대상인 CloudFront 기본·사용자 지정 DNS origin 검증
printf '%s\n' "$image_origin" | awk '
  {
    origin = $0
    if (origin !~ /^https:\/\//) exit 1
    sub(/^https:\/\//, "", origin)
    sub(/\/+$/, "", origin)
    parts = split(origin, authority, ":")
    if (parts > 2 || authority[1] == "") exit 1
    if (parts == 2 && (authority[2] !~ /^[0-9]+$/ || authority[2] + 0 < 1 || authority[2] + 0 > 65535)) exit 1
    count = split(authority[1], labels, ".")
    for (i = 1; i <= count; i++) {
      if (labels[i] !~ /^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?$/ || length(labels[i]) > 63) exit 1
    }
    if (length(authority[1]) > 253) exit 1
  }
' || fail "backend.env has invalid HTTPS origin for FOOD_IMAGES_BASE_URL"

batch_image_storage=$(require_value "$BATCH_ENV" FOOD_IMAGE_STORAGE_TYPE batch.env)
[ "$batch_image_storage" = s3 ] || fail "batch.env must use s3 for FOOD_IMAGE_STORAGE_TYPE"
batch_image_bucket=$(require_value "$BATCH_ENV" FOOD_IMAGES_S3_BUCKET batch.env)
printf '%s\n' "$batch_image_bucket" | awk '
  {
    if (length($0) < 3 || length($0) > 63 || $0 !~ /^[a-z0-9][a-z0-9.-]*[a-z0-9]$/ || $0 ~ /\.\./) exit 1
    if ($0 ~ /^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$/) exit 1
    count = split($0, labels, ".")
    for (i = 1; i <= count; i++) {
      if (labels[i] !~ /^[a-z0-9]([a-z0-9-]*[a-z0-9])?$/) exit 1
    }
  }
' || fail "batch.env has invalid FOOD_IMAGES_S3_BUCKET"
batch_image_region=$(require_value "$BATCH_ENV" AWS_REGION batch.env)
[ "$batch_image_region" = ap-northeast-2 ] || fail "batch.env must use ap-northeast-2 for AWS_REGION"

backend_client_id=$(require_value "$BACKEND_ENV" APPLE_CLIENT_ID backend.env)
require_value "$BACKEND_ENV" APPLE_TEAM_ID backend.env >/dev/null
require_value "$BACKEND_ENV" APPLE_KEY_ID backend.env >/dev/null
require_value "$BACKEND_ENV" APPLE_PRIVATE_KEY backend.env >/dev/null
active_key_version=$(require_value \
  "$BACKEND_ENV" APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION backend.env)
backend_encryption_keys=$(require_value \
  "$BACKEND_ENV" APPLE_CREDENTIAL_ENCRYPTION_KEYS backend.env)
backend_policy_version=$(require_value \
  "$BACKEND_ENV" HISTORY_USAGE_CONSENT_POLICY_VERSION backend.env)

batch_client_id=$(require_value "$BATCH_ENV" APPLE_CLIENT_ID batch.env)
require_value "$BATCH_ENV" APPLE_TEAM_ID batch.env >/dev/null
require_value "$BATCH_ENV" APPLE_KEY_ID batch.env >/dev/null
require_value "$BATCH_ENV" APPLE_PRIVATE_KEY batch.env >/dev/null
batch_encryption_keys=$(require_value \
  "$BATCH_ENV" APPLE_CREDENTIAL_ENCRYPTION_KEYS batch.env)
batch_reencryption_enabled=$(require_value \
  "$BATCH_ENV" APPLE_CREDENTIAL_REENCRYPTION_ENABLED batch.env)
require_value "$BATCH_ENV" APPLE_CREDENTIAL_REENCRYPTION_CRON batch.env >/dev/null
batch_reencryption_batch_size=$(require_value \
  "$BATCH_ENV" APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE batch.env)
batch_policy_version=$(require_value \
  "$BATCH_ENV" HISTORY_USAGE_CONSENT_POLICY_VERSION batch.env)

[ "$backend_client_id" = "$batch_client_id" ] \
  || fail "APPLE_CLIENT_ID differs between backend.env and batch.env"
[ "$backend_encryption_keys" = "$batch_encryption_keys" ] \
  || fail "APPLE_CREDENTIAL_ENCRYPTION_KEYS differs between backend.env and batch.env"
[ "$backend_policy_version" = "$batch_policy_version" ] \
  || fail "HISTORY_USAGE_CONSENT_POLICY_VERSION differs between backend.env and batch.env"

case ",$backend_encryption_keys," in
  *",$active_key_version="*) ;;
  *) fail "APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION is absent from the key ring" ;;
esac

case "$batch_reencryption_enabled" in
  true)
    batch_active_key_version=$(require_value \
      "$BATCH_ENV" APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION batch.env)
    [ "$batch_active_key_version" = "$active_key_version" ] \
      || fail "APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION differs between backend.env and batch.env"
    case ",$batch_encryption_keys," in
      *",$batch_active_key_version="*) ;;
      *) fail "batch APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION is absent from the key ring" ;;
    esac
    ;;
  false) ;;
  *) fail "batch.env has invalid APPLE_CREDENTIAL_REENCRYPTION_ENABLED" ;;
esac

case "$batch_reencryption_batch_size" in
  ""|*[!0-9]*|0) fail "batch.env has invalid APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE" ;;
esac

echo "deployment environment validation passed"
