#!/usr/bin/env bash
set -euo pipefail

# Amazon Linux 2023 테스트 호스트의 최초 부팅용 준비
dnf install -y docker python3 openssl
systemctl enable --now docker
systemctl enable --now amazon-ssm-agent

if ! docker compose version >/dev/null 2>&1; then
  compose_tmp=$(mktemp -d)
  compose_url=https://github.com/docker/compose/releases/download/v2.40.3/docker-compose-linux-x86_64
  curl -fsSL "$compose_url" -o "$compose_tmp/docker-compose-linux-x86_64"
  curl -fsSL "$compose_url.sha256" -o "$compose_tmp/checksum"
  (cd "$compose_tmp" && sha256sum -c checksum)
  install -D -m 755 "$compose_tmp/docker-compose-linux-x86_64" /usr/local/lib/docker/cli-plugins/docker-compose
fi

# 기존 swap 파일과 설정 보존
if [[ ! -e /swapfile ]]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  if ! awk '$1 == "/swapfile" { found = 1 } END { exit !found }' /etc/fstab; then
    printf '/swapfile swap swap defaults 0 0\n' >> /etc/fstab
  fi
fi

docker info >/dev/null
systemctl is-active --quiet amazon-ssm-agent
printf 'Load-test host bootstrap completed\n'
