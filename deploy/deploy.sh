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

"$DEPLOY_DIR/validate-env.sh" "${BACKEND_ENV_FILE:?}" "${BATCH_ENV_FILE:?}"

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

# 롤백이 실패 컨테이너를 교체하기 전에 상태·기동 오류를 SSM stdout에 보존
# SSM stderr의 Compose 진행 로그와 분리하고 API 출력 상한 안으로 제한
echo "--- failed backend diagnostics ---"
backend_id=$(timeout -k 2 5 docker compose --env-file "$STATE_FILE" ps --all --quiet backend 2>/dev/null) || backend_id=
if [ -n "$backend_id" ]; then
  timeout -k 2 5 docker inspect --format \
    '{"status":{{json .State.Status}},"exitCode":{{.State.ExitCode}},"oomKilled":{{.State.OOMKilled}},"health":{{if .State.Health}}{{json .State.Health.Status}}{{else}}null{{end}}}' \
    "$backend_id" 2>/dev/null | tail -c 4000 || true
fi
echo "--- failed backend startup logs (last 200 lines, at most 16000 bytes) ---"
timeout -k 2 10 docker compose --env-file "$STATE_FILE" logs --no-color --tail=200 backend 2>/dev/null | tail -c 16000 || true
printf '\n%s\n' "--- end failed backend diagnostics ---"

echo "deployment failed; restoring previous image tag" >&2
if [ -f "$PREVIOUS_FILE" ]; then
  cp "$PREVIOUS_FILE" "$STATE_FILE"
  if docker compose --env-file "$STATE_FILE" up -d --remove-orphans --wait; then
    docker compose --env-file "$STATE_FILE" restart nginx
  fi
fi
exit 1
