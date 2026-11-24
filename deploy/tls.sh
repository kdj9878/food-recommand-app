#!/usr/bin/env sh
set -eu

CERT_NAME=${TLS_CERT_NAME:-api.meochuri.xyz}
CERTIFICATE_DOMAINS=${TLS_DOMAINS:-"api.meochuri.xyz meochuri.xyz"}
DEPLOY_DIR=${DEPLOY_DIR:-/opt/recommend-food/app}
STATE_FILE="$DEPLOY_DIR/.deploy.env"

# TLS 작업에는 애플리케이션 비밀값 없이 Compose 필수 경로만 제공
export BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null

cd "$DEPLOY_DIR"

if [ ! -s "$STATE_FILE" ]; then
  echo "$STATE_FILE must exist" >&2
  exit 1
fi

copy_certificate() {
  LIVE_DIR="$DEPLOY_DIR/certbot/conf/live/$CERT_NAME"
  test -s "$LIVE_DIR/fullchain.pem"
  test -s "$LIVE_DIR/privkey.pem"
  install -m 644 -T "$LIVE_DIR/fullchain.pem" "$DEPLOY_DIR/nginx/certs/fullchain.pem"
  install -m 600 -T "$LIVE_DIR/privkey.pem" "$DEPLOY_DIR/nginx/certs/privkey.pem"
  docker compose --env-file "$STATE_FILE" exec -T nginx nginx -t
  docker compose --env-file "$STATE_FILE" exec -T nginx nginx -s reload
}

run_certbot() {
  docker compose --env-file "$STATE_FILE" --profile tls run --rm certbot "$@"
}

issue_certificate() {
  EMAIL=$1
  set -- certonly \
    --webroot --webroot-path /var/www/certbot \
    --cert-name "$CERT_NAME" \
    --email "$EMAIL" --agree-tos --no-eff-email \
    --non-interactive --expand

  for DOMAIN in $CERTIFICATE_DOMAINS; do
    set -- "$@" --domain "$DOMAIN"
  done

  run_certbot "$@"
}

case "${1:-}" in
  issue)
    EMAIL=${2:?usage: $0 issue <email>}
    mkdir -p certbot/conf certbot/www nginx/certs
    chmod 755 certbot/www
    issue_certificate "$EMAIL"
    copy_certificate
    ;;
  renew)
    run_certbot renew --cert-name "$CERT_NAME" --no-random-sleep-on-renew
    copy_certificate
    ;;
  dry-run)
    run_certbot renew --cert-name "$CERT_NAME" --dry-run --no-random-sleep-on-renew
    ;;
  install-timer)
    cat > /etc/systemd/system/recommend-food-certbot-renew.service <<EOF
[Unit]
Description=Renew recommend-food TLS certificate
Requires=docker.service
After=docker.service network-online.target

[Service]
Type=oneshot
ExecStart=$DEPLOY_DIR/tls.sh renew
EOF
    cat > /etc/systemd/system/recommend-food-certbot-renew.timer <<EOF
[Unit]
Description=Run recommend-food TLS certificate renewal twice daily

[Timer]
OnCalendar=*-*-* 03,15:17:00
RandomizedDelaySec=1800
Persistent=true

[Install]
WantedBy=timers.target
EOF
    systemctl daemon-reload
    systemctl enable --now recommend-food-certbot-renew.timer
    ;;
  *)
    echo "usage: $0 {issue <email>|renew|dry-run|install-timer}" >&2
    exit 2
    ;;
esac
