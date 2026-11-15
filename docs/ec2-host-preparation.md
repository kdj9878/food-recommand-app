# EC2 호스트 재구축·복구 준비

이 문서는 음식 추천 서비스의 Backend, Batch, MySQL과 Redis를 단일 EC2에서
운영하기 위한 호스트·Docker·데이터 저장소의 재구축 및 복구 확인 절차다.
과거 사양과 실제 설치·재부팅 결과는 [Notion AWS 초기 구축 이력](https://app.notion.com/p/41902e5184fb81198de8d23a3fd4acb4)에서 관리한다.
기존 디스크·Swap·설정·데이터 볼륨을 먼저 확인하고 이미 구성된 항목의 초기 생성 명령을 반복하지 않는다.

## 구성 기준

아래는 기존 배포 구조의 재구축 기준이며 현재 호스트를 조회한 결과가 아니다.
실제 대상의 OS·아키텍처·디스크·자원과 Compose 설정을 대조한 뒤 적용한다.
설치 버전과 바이너리는 대상 환경에 맞게 확인하며 과거 설치 성공을 현재 검증으로 사용하지 않는다.

- 운영체제: Amazon Linux 2023
- vCPU: 2
- 메모리: 약 4 GiB
- 루트 EBS: gp3 30 GiB
- 루트 파일시스템: XFS
- Swap: 2 GiB
- 원격 관리: AWS Systems Manager Session Manager
- Docker Engine과 Compose 플러그인: 대상 환경에서 호환 버전 확인
- MySQL: 8.4
- Redis: 7.4
- 데이터 저장소 노출 범위: EC2 loopback 전용

## 1. SSH 임시 접속

Session Manager 설정 전에는 SSH 키 권한을 제한하고 EC2에 임시로 접속한다.

```bash
chmod 400 "meochuri-instance-key.pem"
ssh -i "meochuri-instance-key.pem" ec2-user@<EC2_PUBLIC_DNS>
```

보안 그룹의 SSH 인바운드는 `0.0.0.0/0`으로 열지 않고 현재 관리자의 공인
IP 주소 하나만 허용한다.

```text
유형: SSH
프로토콜: TCP
포트: 22
소스: <ADMIN_PUBLIC_IP>/32
```

Session Manager 접속을 확인한 뒤에는 이 SSH 인바운드 규칙을 삭제한다.

## 2. Session Manager 설정

### 2.1 EC2 IAM 역할

EC2에 연결할 IAM 역할을 생성하거나 기존 역할을 사용하고 다음 AWS 관리형
정책을 연결한다.

```text
AmazonSSMManagedInstanceCore
```

AWS 콘솔의 `EC2 > 인스턴스 > 작업 > 보안 > IAM 역할 수정`에서 해당 역할을
인스턴스에 연결한다.

### 2.2 네트워크 조건

Session Manager 자체를 위한 인바운드 규칙은 필요하지 않다. EC2에서 AWS
Systems Manager 엔드포인트로 통신할 수 있도록 아웃바운드 HTTPS 443을
허용한다.

퍼블릭 서브넷을 사용하는 경우 연결된 라우팅 테이블에 다음 경로가 있어야
한다.

```text
0.0.0.0/0 -> Internet Gateway
```

### 2.3 SSM Agent 확인

EC2 내부에서 SSM Agent의 설치, 자동 시작과 실행 상태를 확인한다.

```bash
sudo systemctl status amazon-ssm-agent
sudo systemctl enable --now amazon-ssm-agent
sudo systemctl restart amazon-ssm-agent
sudo systemctl is-active amazon-ssm-agent
```

정상 결과는 다음과 같다.

```text
active
```

문제가 있으면 서비스 로그와 Agent 로그를 확인한다.

```bash
sudo journalctl -u amazon-ssm-agent -n 100 --no-pager
sudo grep -Ei "error|failed|denied" \
  /var/log/amazon/ssm/amazon-ssm-agent.log \
  | tail -n 30
```

AWS 콘솔의 `EC2 > 인스턴스 > 연결 > 세션 관리자`에서 실제 접속을 확인한
후 SSH 22번 인바운드 규칙을 제거한다.

## 3. 루트 EBS 확장

### 3.1 EBS 볼륨 수정

AWS 콘솔의 `EC2 > Elastic Block Store > 볼륨`에서 인스턴스의 루트 볼륨을
선택하고 `작업 > 볼륨 수정`을 실행한다.

```text
볼륨 유형: gp3
크기: 30 GiB
IOPS: 3000
처리량: 125 MiB/s
```

`Replace root volume`은 볼륨 확장 기능이 아니므로 사용하지 않는다. 볼륨 수정
상태가 `optimizing` 또는 `completed`가 되면 EC2 내부 작업을 진행한다.

### 3.2 파티션과 XFS 파일시스템 확장

먼저 디스크, 파티션과 파일시스템 상태를 확인한다.

```bash
lsblk
df -hT
```

루트 디스크 `/dev/nvme0n1`은 30 GiB지만 루트 파티션
`/dev/nvme0n1p1`이 8 GiB라면 파티션을 확장한다.

```bash
sudo growpart /dev/nvme0n1 1
```

루트 파일시스템이 XFS이므로 마운트 지점 `/`까지 확장한다.

```bash
sudo xfs_growfs -d /
```

결과를 확인한다.

```bash
lsblk
df -hT
```

`/dev/nvme0n1p1`과 루트 파일시스템 `/`가 약 30 GiB로 표시되어야 한다.

## 4. Swap 2 GiB 설정

Swap 파일을 생성한다.

```bash
sudo dd if=/dev/zero of=/swapfile bs=1M count=2048 status=progress
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
```

재부팅 후에도 자동 활성화되도록 `/etc/fstab`에 한 번만 등록한다.

```bash
grep -q '^/swapfile ' /etc/fstab || \
  echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
```

Swap을 일반 메모리보다 우선 사용하지 않도록 swappiness를 낮게 설정한다.

```bash
echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-swap.conf
sudo sysctl --system
```

설정 결과를 확인한다.

```bash
free -h
swapon --show
```

정상 상태에서는 `/swapfile`이 2 GiB로 표시된다.

## 5. Docker와 Compose 설치

### 5.1 Docker Engine 설치

Amazon Linux 2023 패키지를 업데이트하고 Docker를 설치한다.

```bash
sudo dnf update -y
sudo dnf install -y docker
sudo systemctl enable --now docker
```

서비스와 Engine 상태를 확인한다.

```bash
sudo systemctl status docker
sudo docker version
sudo docker run --rm hello-world
```

`Hello from Docker!`가 출력되면 컨테이너 실행 환경이 정상이다.

### 5.2 Docker Compose 플러그인 설치

Amazon Linux 2023 기본 저장소에서 Compose 플러그인 패키지를 찾을 수 있는지
먼저 확인한다.

```bash
sudo dnf install -y docker-compose-plugin
```

패키지를 찾을 수 없으면 Docker 공식 Compose 플러그인을 시스템 전체 경로에
수동 설치한다.

```bash
sudo mkdir -p /usr/local/lib/docker/cli-plugins
sudo curl -SL \
  https://github.com/docker/compose/releases/download/v5.1.2/docker-compose-linux-x86_64 \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
```

설치 결과를 확인한다.

```bash
sudo docker compose version
```

수동 설치한 Compose 플러그인은 패키지 관리자를 통해 자동 업데이트되지 않으므로
업데이트할 때 새 버전의 바이너리로 교체해야 한다.

## 6. 데이터 저장소 운영 디렉터리 준비

MySQL과 Redis의 Compose 설정 및 MySQL 백업 디렉터리를 준비한다.

```bash
sudo mkdir -p /opt/recommend-food/infra
sudo mkdir -p /opt/recommend-food/backups/mysql
sudo chown -R "$(id -u):$(id -g)" /opt/recommend-food
cd /opt/recommend-food/infra
```

MySQL root, 애플리케이션 DB 사용자와 Redis에 서로 다른 임의 비밀번호를
생성한다. 실제 비밀번호를 명령 이력에 직접 입력하지 않는다.

```bash
umask 077
MYSQL_ROOT_SECRET="$(openssl rand -hex 32)"
MYSQL_APP_SECRET="$(openssl rand -hex 32)"
REDIS_SECRET="$(openssl rand -hex 32)"
```

Compose가 읽을 `.env`는 새 구축 대상에서 파일이 없을 때만 생성한다.
기존 `.env`·심볼릭 링크가 있으면 아래 생성 구간을 생략하고 기존 값과 권한을 보존한다.
필요한 설정 변경은 대상 키를 확인한 뒤 최소 범위로 수행한다.

```bash
(
  umask 077
  set -C
  printf '%s\n' \
    "MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_SECRET}" \
    "MYSQL_PASSWORD=${MYSQL_APP_SECRET}" \
    "REDIS_PASSWORD=${REDIS_SECRET}" \
    > .env
)
unset MYSQL_ROOT_SECRET MYSQL_APP_SECRET REDIS_SECRET
chmod 600 .env
```

파일 내용을 출력하지 않고 권한만 확인한다.

```bash
ls -l .env
```

정상 권한은 `-rw-------`다. `.env` 파일을 Git에 추가하거나 로그와 화면에
출력하지 않는다.

## 7. MySQL과 Redis Compose 구성

Infra와 애플리케이션 Compose 프로젝트가 MySQL과 Redis에 직접 접근할 수 있도록
공유 네트워크를 한 번 생성한다. 이미 존재하면 현재 네트워크를 그대로 사용한다.

```bash
sudo docker network inspect recommend-food-private >/dev/null 2>&1 || \
  sudo docker network create recommend-food-private
```

`/opt/recommend-food/infra/compose.yml`을 다음과 같이 작성한다.

```yaml
name: recommend-food-infra

services:
  mysql:
    image: mysql:8.4
    restart: unless-stopped
    networks:
      - private
    ports:
      - "127.0.0.1:3306:3306"
    environment:
      MYSQL_DATABASE: food-recommend-service
      MYSQL_USER: recommend_food
      MYSQL_PASSWORD: ${MYSQL_PASSWORD}
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD}
      TZ: Asia/Seoul
    command:
      - --character-set-server=utf8mb4
      - --collation-server=utf8mb4_unicode_ci
      - --innodb-buffer-pool-size=512M
      - --max-connections=100
    volumes:
      - mysql-data:/var/lib/mysql
    healthcheck:
      test:
        - CMD-SHELL
        - mysqladmin ping -h 127.0.0.1 -uroot -p"$$MYSQL_ROOT_PASSWORD" --silent
      interval: 10s
      timeout: 5s
      retries: 10
      start_period: 40s
    mem_limit: 1g
    stop_grace_period: 1m
    logging:
      driver: json-file
      options:
        max-size: 10m
        max-file: "5"

  redis:
    image: redis:7.4
    restart: unless-stopped
    networks:
      - private
    ports:
      - "127.0.0.1:6379:6379"
    environment:
      REDIS_PASSWORD: ${REDIS_PASSWORD}
    command:
      - sh
      - -c
      - >-
        exec redis-server
        --appendonly yes
        --appendfsync everysec
        --requirepass "$$REDIS_PASSWORD"
        --maxmemory 192mb
        --maxmemory-policy allkeys-lru
    volumes:
      - redis-data:/data
    healthcheck:
      test:
        - CMD-SHELL
        - redis-cli -a "$$REDIS_PASSWORD" ping | grep -q PONG
      interval: 10s
      timeout: 5s
      retries: 10
      start_period: 10s
    mem_limit: 256m
    stop_grace_period: 30s
    logging:
      driver: json-file
      options:
        max-size: 10m
        max-file: "5"

volumes:
  mysql-data:
  redis-data:

networks:
  private:
    external: true
    name: recommend-food-private
```

Compose 파일 권한을 제한한다.

```bash
cd /opt/recommend-food/infra
chmod 600 compose.yml
ls -la
```

비밀번호가 치환된 설정을 출력하지 않고 Compose 구문만 검증한다.

```bash
sudo docker compose config --quiet
```

`sudo docker compose config`는 치환된 비밀번호를 화면에 출력할 수 있으므로
운영 환경에서 사용하지 않는다.

이미지를 내려받고 서비스를 기동한다.

```bash
sudo docker compose pull
sudo docker compose up -d
sudo docker compose ps
```

MySQL과 Redis가 모두 `running (healthy)` 상태인지 확인한다. 초기 MySQL 기동은
데이터 디렉터리 초기화로 인해 시간이 걸릴 수 있다.

공유 네트워크에 두 컨테이너가 연결됐는지 확인한다.

```bash
sudo docker network inspect recommend-food-private \
  --format '{{range .Containers}}{{println .Name}}{{end}}'
```

출력에는 `recommend-food-infra-mysql-1`과 `recommend-food-infra-redis-1`이
포함되어야 한다. 애플리케이션 배포 후에는 Backend와 Batch 컨테이너도 같은
네트워크에 표시된다.

호스트의 수신 주소를 확인한다.

```bash
sudo ss -lntp | grep -E ':(3306|6379)\b'
```

정상 상태에서는 다음 loopback 주소만 표시된다.

```text
127.0.0.1:3306
127.0.0.1:6379
```

`0.0.0.0:3306` 또는 `0.0.0.0:6379`가 표시되면 외부 인터페이스에도 노출된
상태이므로 컨테이너를 중지하고 포트 바인딩을 수정한다. EC2 보안 그룹에도
3306과 6379 인바운드 규칙을 추가하지 않는다. 애플리케이션 컨테이너는 이
loopback 포트를 통하지 않고 `recommend-food-private` 네트워크에서 `mysql`,
`redis` 서비스 이름으로 직접 접근한다.

### 7.1 MySQL 설정 검증

애플리케이션 DB 사용자로 접속해 MySQL 버전, 서버 문자셋과 collation을
확인한다. 비밀번호는 컨테이너 내부 환경변수에서 읽는다.

```bash
cd /opt/recommend-food/infra
sudo docker compose exec mysql sh -c \
  'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" \
  -e "SELECT VERSION(), @@character_set_server, @@collation_server;"'
```

`VERSION()`은 사용 중인 이미지의 MySQL 8.4 계열과 일치해야 하며,
서버 문자셋 `utf8mb4`와 collation `utf8mb4_unicode_ci`를 확인한다.
실제 응답 버전과 확인 결과는 Notion 구축 이력에 기록한다.

MySQL CLI가 비밀번호 명령행 사용 경고를 출력할 수 있지만 실제 비밀번호 값은
화면에 출력하지 않는다.

### 7.2 Redis 인증과 AOF 영속성 검증

Redis 인증과 응답을 확인한다.

```bash
sudo docker compose exec redis sh -c \
  'redis-cli -a "$REDIS_PASSWORD" ping'
```

정상 결과는 `PONG`이다. 테스트 키를 저장한 뒤 Redis 컨테이너를 재시작한다.

```bash
sudo docker compose exec redis sh -c \
  'redis-cli -a "$REDIS_PASSWORD" SET infra:persistence:test ok'
sudo docker compose restart redis
```

재시작 후 값이 유지되는지 확인하고 테스트 키를 삭제한다.

```bash
sudo docker compose exec redis sh -c \
  'redis-cli -a "$REDIS_PASSWORD" GET infra:persistence:test'
sudo docker compose exec redis sh -c \
  'redis-cli -a "$REDIS_PASSWORD" DEL infra:persistence:test'
```

`GET` 결과가 `ok`, `DEL` 결과가 `1`이면 AOF 영속성 검증에 성공한 것이다.

### 7.3 EC2 재부팅 후 자동 복구 검증

호스트를 재부팅해 Docker, MySQL, Redis, Swap과 SSM Agent가 자동으로 복구되는지
확인한다.

```bash
sudo reboot
```

Session Manager가 다시 온라인이 된 후 재접속해 다음 명령을 실행한다.

```bash
cd /opt/recommend-food/infra
free -h
swapon --show
sudo systemctl is-active docker
sudo systemctl is-active amazon-ssm-agent
sudo docker compose ps
sudo ss -lntp | grep -E ':(3306|6379)\b'
```

다음 조건을 기준으로 복구 여부를 확인하고 실제 결과를 기록한다.

- `/swapfile` 2 GiB 자동 활성화
- Docker 서비스 `active`
- SSM Agent `active`
- MySQL 컨테이너 `healthy`
- Redis 컨테이너 `healthy`
- MySQL `127.0.0.1:3306` 수신
- Redis `127.0.0.1:6379` 수신

`ss` 출력의 원격 주소 열에 표시되는 `0.0.0.0:*`는 모든 원격 주소에서 수신한다는
뜻이 아니다. 로컬 주소 열이 `127.0.0.1`이면 해당 서비스는 loopback에만
바인딩된 상태다.

## 8. 최종 확인

```bash
free -h
nproc
lsblk
df -hT
swapon --show
sudo systemctl is-active amazon-ssm-agent
sudo systemctl is-active docker
sudo docker compose version
cd /opt/recommend-food/infra
sudo docker compose ps
sudo ss -lntp | grep -E ':(3306|6379)\b'
```

대상 구성 기준과 아래 설치·복구 완료 조건을 대조한다. 과거 점검의 성공 상태를 재사용하지 않는다.

- 전체 메모리 약 4 GiB
- vCPU 2개
- 루트 XFS 파일시스템 약 30 GiB
- Swap 2 GiB 활성화
- `amazon-ssm-agent` 상태 `active`
- Docker 서비스 상태 `active`
- Docker Compose 버전 출력 성공
- MySQL과 Redis 컨테이너 상태 `healthy`
- MySQL `127.0.0.1:3306` 바인딩
- Redis `127.0.0.1:6379` 바인딩
- Session Manager 접속 성공
- 보안 그룹에서 불필요한 SSH 22번 인바운드 제거

## 구축·복구 결과 기록

[Notion AWS 초기 구축 이력](https://app.notion.com/p/41902e5184fb81198de8d23a3fd4acb4)에 실행 시점·대상 환경·적용 버전과 변경 범위,
디스크·파일시스템·Swap·서비스·컨테이너·포트 확인 결과 및 미검증 항목을 기록한다.
재시작·영속성 테스트·호스트 재부팅은 실제 서비스 영향과 실행 범위를 확인한 뒤 수행한다.
실제 운영 식별자·환경설정 원문·비밀번호·인증정보는 기록하지 않는다.
