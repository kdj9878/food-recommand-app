#!/usr/bin/env sh
set -eu

if [ "$#" -ne 2 ]; then
  echo "usage: $0 <ecr-registry> <image-tag>" >&2
  exit 2
fi

ECR_REGISTRY=$1
IMAGE_TAG=$2
AWS_REGION=${AWS_REGION:?AWS_REGION is required}
DEPLOY_DIR=${DEPLOY_DIR:-/opt/recommend-food/app}
STATE_FILE="$DEPLOY_DIR/.deploy.env"
PREVIOUS_FILE="$DEPLOY_DIR/.deploy.previous.env"

cd "$DEPLOY_DIR"

if [ ! -s backend.env ] || [ ! -s batch.env ]; then
  echo "backend.env and batch.env must exist" >&2
  exit 1
fi

aws ecr get-login-password --region "$AWS_REGION" \
  | docker login --username AWS --password-stdin "$ECR_REGISTRY"

if [ -f "$STATE_FILE" ]; then
  cp "$STATE_FILE" "$PREVIOUS_FILE"
fi

umask 077
{
  printf 'ECR_REGISTRY=%s\n' "$ECR_REGISTRY"
  printf 'IMAGE_TAG=%s\n' "$IMAGE_TAG"
} > "$STATE_FILE"

if ! docker compose --env-file "$STATE_FILE" pull; then
  [ -f "$PREVIOUS_FILE" ] && cp "$PREVIOUS_FILE" "$STATE_FILE"
  exit 1
fi

if docker compose --env-file "$STATE_FILE" up -d --remove-orphans --wait; then
  docker image prune -f --filter 'until=168h'
  exit 0
fi

echo "deployment failed; restoring previous image tag" >&2
if [ -f "$PREVIOUS_FILE" ]; then
  cp "$PREVIOUS_FILE" "$STATE_FILE"
  docker compose --env-file "$STATE_FILE" up -d --remove-orphans --wait
fi
exit 1
