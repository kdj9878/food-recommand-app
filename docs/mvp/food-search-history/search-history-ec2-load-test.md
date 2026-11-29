# 확정 검색 저장 부하 테스트 준비

## 목적과 현재 상태

로컬 PC에서 테스트 전용 EC2의 확정 검색 저장 API에 부하를 보내 처리 한계,
회원별 잠금 대기, Redis 장애 시 DB 부하 증가와 회복 여부를 측정한다.
추천 API의 기존 [부하 검증 기준](personalized-recommendation-load-test.md)과는 측정 대상이 다르다.

현재 테스트 EC2의 앱·TLS·합성 데이터 준비가 완료됐고 실제 부하 시험은 미실행이다.
Backend·Batch·MySQL health, HTTPS 인증서·대상 표시, 과거 검색 100,000건 적재와
Backend·MySQL·Redis 지표 수집을 확인했다. 서버는 터미널 k6 실행을 위해 실행 중이다.

운영과 같은 t3.medium / x86_64, gp3 30 GiB / 3,000 IOPS / 125 MiB/s,
CPU Unlimited, IMDSv2 필수를 사용하며 테스트 루트 볼륨은 암호화했다.
전용 SSO 프로필·EC2 역할·테스트 보안 그룹을 사용하고 HTTPS는 현재 로컬 PC IP에만 허용한다.
다음 단계는 아래 k6 명령으로 부하를 실행하고 결과 확인 후 finish로 자원을 정리하는 것이다.

실행 역할 이름은 `recommend-food-load-test-ec2`로 고정한다.
[신뢰 정책](../../../deploy/load-test-ec2-trust-policy.json)은 EC2만 역할을 수임하도록 하고,
SSM 접속을 위한 AWS 관리형 `AmazonSSMManagedInstanceCore`와
[이미지 pull 정책](../../../deploy/load-test-ec2-image-pull-policy.json)을 연결한다.
이미지 pull 범위는 서울 리전 Backend·Batch ECR 저장소 두 개다.
정책의 `${AWS_ACCOUNT_ID}`는 적용 시 대상 계정으로 치환하며 원본에는 실제 식별자를 저장하지 않는다.
운영 Secret 읽기·ECR push·IAM 관리 권한은 실행 역할에 부여하지 않는다.
테스트 Secret을 사용할 경우 해당 테스트 자원만 읽도록 별도 준비하고, 준비 전에는 앱을 실행하지 않는다.

## 테스트 서버 구성안

| 항목 | 구성 | 생성 전 확인 |
| --- | --- | --- |
| 리전 | 서울 ap-northeast-2 | 실제 운영 리전 |
| 인스턴스 | 운영과 같은 유형·CPU 아키텍처의 On-Demand 1대 | 유형, T 계열 크레딧 모드·잔액 |
| OS | Amazon Linux 2023 | 실제 운영 AMI·아키텍처 |
| 자원 기준 | 2 vCPU, 약 4 GiB RAM, 2 GiB swap | 실제 운영 자원·swap |
| 디스크 기준 | gp3 30 GiB | 운영 IOPS·처리량, 테스트 데이터 저장 여유 |
| 서비스 | Nginx, Backend, Batch, MySQL 8.4, Redis 7.4 | 실제 이미지 digest·설정 |
| 컨테이너 메모리 | Backend 1 GiB, Batch 1 GiB, MySQL 1 GiB, Redis 256 MiB, Nginx 128 MiB | 실제 운영 제한과 대조 |
| 네트워크 | 테스트 전용 보안 그룹, 로컬 PC 공인 IP에서 HTTPS 접근 | 테스트 전용 호스트명·인증서, 공인 IP |
| 관리 | SSM Session Manager | 테스트 역할의 SSM·ECR 읽기·테스트 Secret 접근 권한 |
| 데이터 | 테스트 회원·동의·합성 검색 이력, 기존 음식 시드 | 회원 수, 이력 수, 데이터 분포 |

운영 DB·Redis·데이터 볼륨·Secret을 공유하지 않는다. 운영 스냅샷을 그대로 복제하지 않는다.
테스트 설정에는 별도의 DB·Redis 암호와 JWT 서명키를 사용한다.
보안 그룹은 DB·Redis·관리 지표 포트를 외부에 개방하지 않는다.

호스트 구성은 [EC2 준비 절차](../../ec2-host-preparation.md), 앱 실행은
[배포 절차](../../server-deployment-pipeline.md)의 기존 구성을 재사용한다.
운영 배포 workflow의 대상이나 운영 DNS는 변경하지 않는다.
운영 Nginx 설정에는 운영 도메인·인증서 경로가 고정되어 있으므로 테스트 호스트에 맞춘
별도 설정과 인증서가 필요하다. 인증서 검증을 끈 상태를 최종 측정 기준으로 사용하지 않는다.

## 인증 복구 후 읽기 전용 확인

EC2 조회 가능한 AWS 프로필로 로그인하고 다음 명령으로 비식별 사양을 조회한다.
아래 PROFILE은 실제 프로필명으로 교체한다. 자격 증명이나 토큰을 결과 문서에 기록하지 않는다.

```bash
aws sso login --profile PROFILE
aws ec2 describe-instances --profile PROFILE --region ap-northeast-2 \
  --query 'Reservations[].Instances[].{Type:InstanceType,State:State.Name,Architecture:Architecture,RootDeviceType:RootDeviceType}' \
  --output json --no-cli-pager
```

운영 대상은 로컬에서 식별하고 해당 대상의 EBS 성능·CPU 크레딧 모드·배포 이미지·
MySQL/Redis 설정·JVM·DB pool 설정을 읽기 전용으로 대조한다.
실제 운영 식별자는 저장소나 테스트 결과에 추가하지 않는다.
EC2 조회 권한이 있는 프로필과 테스트 자원 생성 권한은 별도로 확인한다.

## 로컬 부하 발생 준비

로컬에는 Docker로 k6를 실행한다. 공식 `grafana/k6` 이미지에서 k6 v2.4.0 실행을 확인했다.
재현 시에는 이동하는 latest 태그 대신 확인한 이미지 digest를 사용한다.

```bash
docker run --rm grafana/k6@sha256:3d8e5c7f1d53ec59408c2ffbd9943602a0985ffcbd4a2430ec00f3ffca89796e version
```

서버의 최초 부팅 준비 원본은 [호스트 준비 스크립트](../../../deploy/load-test-host-user-data.sh)다.
Docker·Python·OpenSSL 설치, SSM Agent 시작과 swap 2 GiB 준비를 포함한다.
현재 검증은 Bash 구문 확인이며 실제 EC2에서의 부팅 검증은 아직 수행하지 않았다.
서버 준비 후 테스트 전용 회원별 유효한 토큰을 로컬 비추적 파일에 보관한다.
토큰을 명령 인자·콘솔·결과 파일에 출력하지 않고 기존 인증·동의 흐름을 유지한다.
테스트 중 토큰 만료로 401이 발생하지 않도록 유효기간과 갱신 방식을 먼저 확인한다.

### 합성 데이터와 토큰 준비

[준비 스크립트](../../../scripts/prepare_search_load_test.py)는 테스트 DB에 넣을 활성 회원
100명·검색 이력 활용 동의와 철회 회원 1명, HS256 액세스 토큰을 생성한다.
101명 모두에게 생성 기준 UTC 시각에 시행 중인 최신 필수 약관 동의를 추가한다.
동의 SQL은 합성 회원 ID로 범위를 제한하고 동일 문서의 AGREED 이력이 있으면 추가하지 않는다.
외부 Google·Apple 로그인 공급자에 부하를 보내지 않고 검색 저장 경로를 검증하기 위한
합성 계정이다. 실제 SSO 로그인 성능은 이 테스트의 범위에 포함하지 않는다.
서버의 기존 JWT 서명 검증과 회원·동의 조회는 그대로 사용한다.

```bash
python3 scripts/prepare_search_load_test.py \
  --output artifacts/load-test/new-run/bundle \
  --members 100 --policy-version 2026-09-01
```

출력 디렉터리는 새 경로여야 하며 기존 키·파일은 덮어쓰지 않는다.
디렉터리 권한은 700, 파일 권한은 600이다. 산출물은 Git 제외 대상인 artifacts 아래에 둔다.

| 파일 | 사용 범위 |
| --- | --- |
| fixtures.sql | 마이그레이션을 마친 테스트 DB에만 INSERT. 기존 행 수정·삭제 없음 |
| backend-auth.env | 테스트 Backend에만 JWT_SECRET·동의 정책 버전 주입. 운영 키를 읽지 않고 새 키 생성 |
| testdata.json | 로컬 k6에만 전달할 회원·토큰·runId·만료 시각. 서명키 미포함 |
| verification.sql | 생성 회원들의 동의 상태와 실험 검색어별 실제 저장 건수 확인 |

토큰 유효기간은 생성 후 3시간이다. 실제 실행 직전에 생성하고 만료 시 새 경로로
데이터·키·토큰을 다시 준비한다. 새 키를 테스트 Backend에 적용하고 새 회원 SQL을
적용한 뒤 아래 서버 표시도 갱신한다. 기존 파일을 초기화하거나 덮어쓰지 않는다.
Backend와 Batch의 HISTORY_USAGE_CONSENT_POLICY_VERSION은 번들의 정책 버전으로 맞춘다.

### k6 실행

[실행 스크립트](../../../scripts/load-test/search-history.js)는 대상 health 응답의
X-Load-Test-Id 헤더가 번들 runId와 같은지 확인한다.
테스트 전용 Nginx에서만 이 헤더를 설정하고 운영 서버에는 추가하지 않는다.
그 뒤 모든 정상 회원의 저장, 철회 회원의 미저장, 잘못된 토큰의 401,
음수 결과 수의 400을 확인한다. 하나라도 실패하면 본 부하를 시작하지 않는다.
이 준비 요청은 phase=preflight로 분리되며 신규·중복 카운터와 부하 p95에는 포함하지 않는다.

아래 명령은 테스트 전용 HTTPS endpoint와 데이터를 서버에 준비한 다음 실행한다.
BUNDLE_DIR은 준비한 번들의 절대 경로, TEST_ORIGIN은 경로 없는 테스트 HTTPS origin이다.
테스트 인증서를 사용할 때도 k6가 신뢰할 CA를 명시해 인증서 검증을 유지한다.

```bash
RESULT_DIR=$(mktemp -d "$PWD/artifacts/load-test-results.XXXXXX")
docker run --rm --user "$(id -u):$(id -g)" \
  --mount "type=bind,src=$PWD/scripts/load-test,dst=/scripts,readonly" \
  --mount "type=bind,src=$BUNDLE_DIR/testdata.json,dst=/data/testdata.json,readonly" \
  --mount "type=bind,src=$RESULT_DIR,dst=/output" \
  -e BASE_URL="$TEST_ORIGIN" -e MODE=unique \
  -e RPS=1 -e DURATION_SECONDS=60 -e VUS=100 \
  grafana/k6@sha256:3d8e5c7f1d53ec59408c2ffbd9943602a0985ffcbd4a2430ec00f3ffca89796e \
  run /scripts/search-history.js
```

MODE는 unique(여러 회원·매 요청 다른 검색), duplicate(여러 회원·회원별 같은 검색),
single(한 회원·매 요청 다른 검색) 중 하나다. 단계별로 RPS를 변경하고 결과 디렉터리는
매번 새로 만든다. VUS는 10초 요청 timeout을 고려해 늘리되 로컬 자원 한계와
dropped_iterations를 함께 관찰한다. 기본 100 VU가 모든 목표 RPS를 보장하지 않는다.

결과 summary.json에는 실행 조건·실제 신규/중복 응답·실패율·p95/p99·미전송 iteration
등 집계 지표만 저장한다. 토큰·회원 ID·응답 본문은 기록하지 않는다.
준비 단계에 대한 HTTP 401·400은 의도된 검증이므로 전체 HTTP 오류율 대신
본 부하의 load_failure 지표로 판정한다.
HTTP 200이어도 recorded=false, 잘못된 응답 계약 또는 잘못된 대상 헤더면 실패다.
터미널에는 사전 검증 단계·회원 수 진행률, 본 부하 시작과 약 5초 간격의 예약 요청 진행 로그를 표시한다.
실패 메시지에는 회원 순번·HTTP 상태만 기록하고 식별자·토큰·응답 본문은 출력하지 않는다.
summary.json의 status·preflightPassed·loadExecuted로 사전 검증 실패와 본 부하 결과를 구분한다.
본 부하 요청이 없으면 loadFailureRate는 null이며 실패율 0%로 표시하지 않는다.

### 도구 검증 결과

- Python 회귀 테스트 5개 통과: JWT 계약, UTC 시각, 입력 경계, 파일 보존·권한과 민감 값 비출력.
- Node 회귀 테스트 5개 통과: 요청 분포·설정·응답 계약. workload.js 라인·분기 커버리지 100%.
- 실제 Docker k6와 로컬 계약 서버의 테스트 4개(하위 시나리오 17개) 통과:
  세 가지 분포, 대상 표시·인증·동의·요청 검증 실패 시 부하 시작 방지,
  HTTP 200 미저장·잘못된 JSON/계약·HTTP 오류·네트워크 단절·대상 표시 변경 실패 처리,
  신규·중복·오류 건수 대조와 지속 실패 시 설정 시간 전에 중단.
- Testcontainers MySQL 8.4에서 전체 Flyway 마이그레이션 후 fixture SQL과 검증 SQL 실행 성공.
  기존 JwtTokenService로 생성 토큰 검증 성공, 다른 서명키·만료 토큰 거부 확인.
- Backend 전체 테스트 결과 XML 기준 578개 통과(실패·스킵 0), Javadoc 검사 통과.
- 터미널 준비·정리·스택·데이터 생성 Python 테스트 18개 통과. 실제 MySQL에서 회원당
  과거 이력 1,000건 생성 SQL까지 실행해 확인했다. MySQL 임시 테이블 재참조 제한은 CTE로 수정했다.
- 새 준비·정리 도구의 trace 라인 커버리지는 manage.py 79.7%, 스택 생성·배포 92.9%다.
  AWS 호출은 대역으로 검증했으며 실제 원격 배포·SSM 파일 회수·지표 수집과 AWS 정리 재시도는
  첫 실환경 실행에서 추가 확인이 필요하다. CLI 진입점과 일부 연결 실패 방어 경로는 미집계다.
- Python 데이터 생성 도구의 표준 trace 라인 커버리지 99.0%. 미집계 한 줄은 별도 subprocess로 실행해
  검증한 CLI 진입점이다. 기존 JWT 클래스의 미커버 3줄은 HMAC 제공자·키 초기화의
  예외 방어 경로이며, 이번 변경에서 해당 운영 코드를 수정하지 않았다.

이는 도구·데이터 계약 검증 결과다. 실제 EC2에서의 TLS·자원 경합·잠금 대기·Redis 장애와
처리량·응답시간은 아직 측정하지 않았다. 로컬 계약 서버의 지연을 성능 성과로 사용하지 않는다.

측정 API는 POST /api/me/food-searches이며 로그인 API 호출 시간은 별도 집계한다.
한 iteration에서 저장 API를 한 번 호출하는 arrival-rate 방식으로 시작한다.
실제 요청 RPS와 dropped_iterations를 함께 기록한다.
로컬 CPU·메모리·업로드 대역폭과 네트워크 지연도 관찰하고 절전·VPN 상태를 고정한다.
로컬이 목표 요청량을 만들지 못한 실행은 서버 처리 한계로 해석하지 않는다.

## 실행 순서와 요청 분포

1. 테스트 전용 URL과 DB·Redis 연결 대상을 검증하고 1 RPS로 1분 smoke test 실행.
2. 5 RPS로 2분 예열 후 10 → 25 → 50 → 100 RPS를 각 5분 적용.
   단계 사이에는 2분 회복 구간을 두고, 정상 처리 가능한 마지막 단계까지 진행.
3. 여러 회원·서로 다른 조건, 여러 회원·반복 조건, 단일 회원 집중을 각각 분리 실행.
4. 안정적으로 처리한 부하를 30분 유지하고 지연·메모리·pool 대기의 누적 확인.
5. 정상 부하에서 Redis 장애·복구를 별도 실행해 DB fallback과 회복 확인.
6. API 단독 측정 후 관련 Batch 집계를 함께 실행하는 실험으로 자원 경합 확인.

첫 실행의 다중 회원 풀은 100명으로 시작하고 결과에 사용 회원 수를 명시한다.
회원 수가 바뀌면 회원 행 잠금 경합도 달라지므로 서로 다른 실험으로 취급한다.
신규 저장 부하는 실험별 식별 접두사와 순번으로 검색 조건을 달리해 중복 제거를 피한다.
중복 부하는 회원별 조건을 고정한다. 5분 TTL 만료·키 퇴거·실패가 있으면 추가 저장이
가능하므로 전체 실행에서 무조건 회원당 한 건으로 판단하지 않는다.
기본 동의 상태를 모두 현재 정책 동의로 맞추고 recorded=false는 정상 저장 성공에서 제외한다.
외부 API를 호출하는 수집 Job은 API 부하 측정 동안 비활성화한다.

## 측정과 판정

| 영역 | 필수 기록 |
| --- | --- |
| 클라이언트 | 목표·실제 RPS, dropped_iterations, p50/p95/p99, 상태 코드별 건수, 네트워크 오류 |
| API 계약 | recorded=true 비율, duplicate 응답 수, 응답 형식 검증 실패 |
| 호스트 | CPU·메모리·swap·디스크 지연·OOM·컨테이너 재시작·T 계열 크레딧 |
| Backend | GC, 요청 스레드, DB pool active/pending/timeout |
| MySQL | 쿼리 지연, 연결 수, 회원 행 잠금 대기·데드락 |
| Redis | 명령 지연, 연결 오류, 메모리, evicted_keys 증가 |
| 정합성 | 실험별 DB 증가 건수, 중복 응답 세션의 최종 DB 존재 여부 |

Prometheus endpoint는 운영 Nginx에서 차단되어 있으므로 외부 공개하지 않고
테스트 호스트 내부에서 수집한다. 호스트 메모리·swap은 별도 OS 지표로 수집한다.
부하 도구의 HTTP 성공 외에 응답 recorded=true와 계약 검증을 성공 조건에 포함한다.
검색어·토큰·회원 식별자를 요청별 로그나 고카디널리티 지표 label로 남기지 않는다.

첫 실험의 임시 판정 기준은 정상 부하에서 p95 ≤ 500 ms, HTTP/네트워크 오류율 < 1%,
DB pool timeout·OOM·재시작 0건이다. 이는 검색 저장 API의 제안 기준으로,
기존 추천 API의 실측 성과나 확정된 서비스 SLO가 아니다.
목표 RPS를 달성하지 못한 실행은 별도 표시하고 원인을 확인한다.
스크립트는 실행 30초 이후 누적 load_failure가 5% 이상이면 중단한다.
이는 최근 30초 이동 구간 판정이 아니다. OOM·재시작은 서버 지표로 별도 감시해 중단한다.
부하 제거 후 2분 안에 지연과 대기열이 예열 수준으로 회복하는지도 기록한다.

Redis 장애 시 중복 저장은 현재 계약상 허용되므로 정상 중복 제거율과 분리해 보고한다.
회원 행 잠금이 유지되므로 단일 회원 결과를 전체 시스템 처리량으로 일반화하지 않는다.

## 비용과 종료

### CLI 인수인계 상태

일반 터미널에서 직접 k6를 실행하는 방식으로 확정했다. Codex CLI는 사용하지 않는다.
아래 준비·실행·정리 명령은 모델을 호출하지 않는다.

```bash
cd /Users/dongjun/recommand-food-app
aws sso login --profile recommend-food-load-test
python3 scripts/load-test/manage.py prepare
```

prepare는 중지된 기존 테스트 인스턴스만 재시작하고 새 공인 IP를 조회한다.
테스트 전용 키·CA·서버 인증서·컨테이너·회원·과거 검색 100,000건을 준비하고,
호스트·컨테이너·pool·DB·Redis 지표 수집을 시작한다.
토큰과 공개 CA는 로컬 비공개 파일로 회수하고 현재 PC IP /32의 HTTPS 443만 허용한다.
로컬에서도 서버 인증서와 대상 표시 헤더를 확인한다. 준비만으로 부하를 보내지 않는다.
원격 배포·TLS·합성 데이터·지표 수집은 실제 EC2에서 확인했다.
준비 중 실패하면 기존 파일을 보존하고 EC2 중지를 시도한다.

준비가 성공하면 출력된 run-k6.sh를 다음처럼 사용한다. 인자는 MODE·RPS·초 단위 실행 시간이다.

```bash
# 최초 정상 경로 확인
bash artifacts/load-test-cli/current/run-k6.sh unique 1 60

# 여러 회원·신규 저장의 단계별 부하. 각 단계 결과를 먼저 확인한 후 다음 단계 진행
bash artifacts/load-test-cli/current/run-k6.sh unique 10 300
bash artifacts/load-test-cli/current/run-k6.sh unique 25 300
bash artifacts/load-test-cli/current/run-k6.sh unique 50 300
VUS=200 bash artifacts/load-test-cli/current/run-k6.sh unique 100 300

# 중복 반복·단일 회원 경합은 각각 별도 실행
bash artifacts/load-test-cli/current/run-k6.sh duplicate 25 300
bash artifacts/load-test-cli/current/run-k6.sh single 25 300
```

단계 사이에는 계획대로 회복 시간을 두고 이전 단계의 summary.json을 확인한다.
각 실행은 새 결과 디렉터리를 만들고, 토큰·서명키를 터미널에 출력하지 않는다.
토큰 만료·목표 표시 오류·인증·동의 실패는 본 부하 시작 전에 차단된다.
서버 재시작 후에는 이전 인증서·주소로 실행하지 않는다.
필요한 정상 부하 검증을 마친 뒤 Redis 장애·복구와 Batch 동시 실행은 별도 시나리오로
진행한다. 위 명령만으로 해당 장애·Batch 시나리오까지 실행된 것으로 간주하지 않는다.

테스트가 끝나면 아래 명령으로 서버 지표·DB 저장 건수를 회수하고 EC2·볼륨·보안 그룹을 정리한다.
실행 전에 k6 프로세스를 모두 종료한다. 결과 archive 검증에 실패하면 인스턴스를 종료하지 않는다.

```bash
python3 scripts/load-test/manage.py finish
```

AWS SSO 인증이 만료되면 로그인 명령을 다시 실행하고 같은 finish 명령으로 이어간다.
이미 회수한 파일은 덮어쓰지 않으며 정리 완료 후 재실행은 추가 작업 없이 끝난다.
로컬 artifacts/load-test-cli/current/results/에 실행별 summary.json,
server-results.tar.gz에 서버 지표·DB 건수·컨테이너 상태를 보존한다.
SSO 사용자·IAM 역할은 재사용을 위해 유지하며 기존 운영 자원은 변경하지 않는다.
준비 실패 후에는 기존 키를 덮어쓰려고 prepare를 반복하지 말고 원인과 서버 상태를 먼저 확인한다.
배포 단계에서 실패해 로컬 작업 경로에 state.json만 남은 경우에는 원인 수정 후
`python3 scripts/load-test/manage.py resume`으로 이어갈 수 있다. 동일 인스턴스·이미지·볼륨과
토큰 잔여 시간 10분 이상을 확인하고, 기존 DB·Redis·JWT·TLS 키를 보존한다.
누락된 Apple 필수 설정은 테스트 전용 EC 키·식별자로 추가한다. 부분 설정이 있으면 자동 수정하지 않는다.
새 공인 IP의 인증서는 기존 CA·서버 키로 별도 파일에 발급한다. 회원·이력은 비어 있을 때만
추가하며, 예상 건수와 다른 중간 상태에서는 중단한다. 기존 결과·토큰 파일이 있으면 자동 재개하지 않는다.
다른 로컬 작업 경로가 필요하면 prepare·finish 양쪽에 같은 --workdir 새경로를 지정한다.

사용자 요청에 따라 이후 실제 부하 실행은 CLI 환경에서 진행한다.
테스트 EC2 1대를 기동해 cloud-init 완료, Docker·Compose, SSM 연결을 확인한 뒤
CLI 인수인계를 위해 중지(stopped)했다. 앱 배포와 실제 부하 요청은 아직 실행하지 않았다.
중지는 디스크를 보존하므로 EBS 보유 비용은 남는다. 테스트 완료 후에는 종료(terminate)와
테스트 볼륨 삭제까지 수행한다.

- AWS 프로필: recommend-food-load-test. 별도 SSO 사용자·세션 구성 완료.
- 실제 인스턴스와 생성 요청 정보는 Git 제외 경로 artifacts/load-test-handoff/에
  파일 권한 600·디렉터리 700으로 보존. 기존 /private/tmp 상태 파일도 보존.
- 인스턴스를 새로 만들지 말고 해당 상태 파일의 테스트 인스턴스를 재시작한다.
  재시작 후 공인 IP를 다시 조회해야 하며 이전 endpoint.json을 그대로 사용하지 않는다.
- 테스트 보안 그룹의 외부 인바운드 규칙은 아직 0개다. HTTPS 443은 부하 발생 PC의
  현재 공인 IP /32에만 허용하고 DB·Redis·관리 포트는 외부에 열지 않는다.
- deploy/load-test-stack.py: 테스트 전용 키·회원·TLS와 Compose 구성 생성 및 배포 도구.
  로컬 구성·인증서·Compose 검사 2개 통과. 실제 원격 배포는 미실행.
- deploy/load-test-monitor.py: 호스트·Docker·pool·DB 잠금·Redis 지표 수집 도구.
  구문 확인 완료. 실제 서버에서의 수집 검증은 미실행.
- scripts/load-test/ssm_run.py: 전용 프로필의 SSM 셸 전송 도구. 명령 echo와 history를
  끄고 stdout을 메모리로 반환하며, 실제 초기화 확인에서 동작 검증.
  회수한 토큰·키 원문을 콘솔이나 로그에 출력하지 않는다.
- 배포 이미지 태그는 상태 파일에 보존. 준비 시점 Backend·Batch·공통 모듈의
  운영 소스는 로컬 HEAD와 해당 이미지 커밋 사이에 차이가 없음을 확인.
- 배포 도구는 합성 과거 검색 이력 100,000건을 추가하고 Batch 스케줄러 10개를
  비활성화한다. 배치 동시 실행 시험은 별도로 관련 집계만 제어해 수행한다.
- TLS 인증서는 재시작 후 새 공인 IP를 SAN에 포함해 생성한다. 테스트 CA는
  k6의 SSL_CERT_FILE에만 지정하고 인증서 검증은 유지한다.
- 새로 작성한 배포·수집 도구는 검토·검증을 마친 뒤 실행한다. 배포 실패 시 컨테이너
  상태와 오류 원인을 확인하고 키·토큰을 출력하지 않는다.
- 부하 시험 결과·서버 지표·DB 저장 건수를 로컬로 회수한 후 인스턴스를 종료하고
  테스트 EBS·보안 그룹 등 잔여 자원을 확인한다. 기존 운영 자원은 보존한다.

실제 인스턴스 유형 확인 후 서울 리전 Linux On-Demand 가격으로 계산한다.
초기 예산은 준비·배포·부하 테스트·결과 회수를 포함한 총 2~3시간과 공인 IPv4 1개를
기준으로 산정한다. 고정된 시간 동안 유지하지 않고 테스트와 결과 회수가 끝나면 바로
인스턴스를 종료(terminate)한다. EBS 비용도 실제 보유 시간으로 계산한다.
2~3시간은 예상 사용 시간이며 자동 종료 시각이나 전체 검증의 완료 보장은 아니다.
실제 소요 시간이 늘어나면 검증 범위와 추가 비용을 확인한다.

예상 비용 = EC2 시간 단가 × 실행 시간 + EBS 보유 비용 + 공인 IPv4 비용
            + 인터넷 송신량 + 지표·로그 + 테스트 Secret + 추가 CPU 크레딧 비용.

실제 운영 인스턴스 유형은 미확정이다. 앞서 산출한 잠정 견적은 서울 t3.medium,
gp3 30 GiB, 공인 IPv4 1개, 계산용 환율 1 USD=1,500원을 가정한다.
총 2~3시간 사용 시 소량의 부가 비용을 포함해 약 500~2,000원을 예상하며,
이는 과금 상한이 아니다. 부가세·실제 결제 환율은 별도이며 생성 직전 단가를 재확인한다.
로컬 부하 발생기는 추가 EC2 비용이 없지만 서버 응답의 인터넷 송신량은 계산에 포함한다.
NAT Gateway·ALB·RDS·ElastiCache는 이 초기 구성에 추가하지 않는다.

- [EC2 가격](https://aws.amazon.com/ec2/pricing/on-demand/)
- [EBS 가격](https://aws.amazon.com/ebs/pricing/)
- [VPC·공인 IPv4 가격](https://aws.amazon.com/vpc/pricing/)

테스트 종료 절차:

1. 부하 전송을 멈추고 회복 구간의 지표와 정합성 확인을 완료한다.
2. 집계 결과·서버 지표·배포 버전·설정 차이를 로컬 PC에 저장하고 파일을 읽을 수 있는지 확인한다.
   토큰·암호·개인정보는 결과 파일에서 제외한다.
3. 생성 시 테스트용 EBS의 DeleteOnTermination 설정을 확인하고, 결과 회수 후 테스트
   인스턴스를 종료(terminate)한다. 단순 중지(stop)를 최종 정리 상태로 사용하지 않는다.
4. 테스트용 EBS 삭제 여부를 확인하고 남은 테스트 전용 볼륨·할당한 Elastic IP를 정리한다.
5. 테스트 전용 Secret·로그·스냅샷·DNS 등 남은 자원은 보존 필요 여부와 잔여 과금을
   확인해 정리한다. Secret 삭제 대기 등 즉시 삭제되지 않는 자원은 남은 상태를 기록한다.

정리 대상은 이번 테스트를 위해 생성한 자원으로 한정한다.
운영 자원·공유 자원과 로컬의 기존 .env·인증서 등 중요 파일은 보존한다.
