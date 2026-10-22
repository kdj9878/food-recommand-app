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

"$DEPLOY_DIR/validate-env.sh" backend.env batch.env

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

# TLS 설정이 최초 동기화된 배포에서도 Nginx가 기동할 수 있도록 임시 인증서를 준비한다.
if [ ! -s nginx/certs/fullchain.pem ] || [ ! -s nginx/certs/privkey.pem ]; then
  mkdir -p nginx/certs
  docker run --rm --entrypoint openssl \
    -v "$DEPLOY_DIR/nginx/certs:/certs" \
    certbot/certbot:v5.7.0 \
    req -x509 -nodes -newkey rsa:2048 -days 1 \
      -keyout /certs/privkey.pem \
      -out /certs/fullchain.pem \
      -subj /CN=api.meochuri.xyz
  chmod 600 nginx/certs/privkey.pem
  chmod 644 nginx/certs/fullchain.pem
fi

# Backend 재생성으로 바뀐 Docker IP를 Nginx가 반드시 다시 조회하도록 재시작 및 검증.
if docker compose --env-file "$STATE_FILE" up -d --remove-orphans --wait \
  && docker compose --env-file "$STATE_FILE" restart nginx \
  && docker compose --env-file "$STATE_FILE" exec -T nginx \
    wget -q --spider http://backend:8080/actuator/health; then
  docker image prune -f --filter 'until=168h'
  exit 0
fi

echo "deployment failed; restoring previous image tag" >&2
if [ -f "$PREVIOUS_FILE" ]; then
  cp "$PREVIOUS_FILE" "$STATE_FILE"
  if docker compose --env-file "$STATE_FILE" up -d --remove-orphans --wait; then
    docker compose --env-file "$STATE_FILE" restart nginx
  fi
fi
exit 1
