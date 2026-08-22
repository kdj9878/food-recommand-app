#!/usr/bin/env sh
set -eu

DOMAIN=${TLS_DOMAIN:-api.meochuri.xyz}
DEPLOY_DIR=${DEPLOY_DIR:-/opt/recommend-food/app}
STATE_FILE="$DEPLOY_DIR/.deploy.env"

cd "$DEPLOY_DIR"

if [ ! -s "$STATE_FILE" ]; then
  echo "$STATE_FILE must exist" >&2
  exit 1
fi

copy_certificate() {
  LIVE_DIR="$DEPLOY_DIR/certbot/conf/live/$DOMAIN"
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

case "${1:-}" in
  issue)
    EMAIL=${2:?usage: $0 issue <email>}
    mkdir -p certbot/conf certbot/www nginx/certs
    chmod 755 certbot/www
    if [ -s "certbot/conf/renewal/$DOMAIN.conf" ]; then
      run_certbot renew --cert-name "$DOMAIN" --no-random-sleep-on-renew
    else
      run_certbot certonly \
        --webroot --webroot-path /var/www/certbot \
        --domain "$DOMAIN" \
        --email "$EMAIL" --agree-tos --no-eff-email \
        --non-interactive
    fi
    copy_certificate
    ;;
  renew)
    run_certbot renew --cert-name "$DOMAIN" --no-random-sleep-on-renew
    copy_certificate
    ;;
  dry-run)
    run_certbot renew --cert-name "$DOMAIN" --dry-run --no-random-sleep-on-renew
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
