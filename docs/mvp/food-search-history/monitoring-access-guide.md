# Prometheus·Grafana 운영 접속 가이드

## 1. 구성과 역할

모니터링 경로는 다음과 같다.

```text
Backend :8080 ─┐
               ├─ /actuator/prometheus → Prometheus :9090 → Grafana :3000
Batch   :8081 ─┘
```

- 애플리케이션의 `/actuator/prometheus`는 현재 지표를 텍스트로 제공한다.
- Prometheus는 endpoint를 주기적으로 수집하고 시계열 데이터를 저장한다.
- Prometheus UI는 target 상태와 PromQL 결과를 확인하는 용도다.
- Grafana는 Prometheus를 datasource로 사용해 대시보드를 제공한다.

저장소에는 Prometheus와 Grafana 실행 구성이 포함되어 있지 않다. 조직의 공용
모니터링 환경을 사용하거나 로컬에 별도로 설치해야 한다.

## 2. 애플리케이션 지표 endpoint 확인

기본 포트 기준 endpoint는 다음과 같다.

| 애플리케이션 | endpoint |
| --- | --- |
| Backend | `http://localhost:8080/actuator/prometheus` |
| Batch | `http://localhost:8081/actuator/prometheus` |

운영 Nginx를 통한 공개 API 도메인은 `/actuator/health`만 허용하며, 메트릭을
포함한 나머지 Actuator 경로에는 `404`를 반환한다. 운영 Prometheus는 Backend와
같은 Docker 네트워크에 연결하고 `backend:8080`을 target으로 사용한다.
이때 공개 도메인의 `404`는 endpoint 비활성화가 아닌 외부 접근 차단 결과다.

Backend의 기본 개발 설정은 `health`, `info`만 노출한다. 로컬에서 Prometheus endpoint를
확인하려면 기동 인수로 노출 범위를 추가한다.

```bash
cd backend
./gradlew bootRun --args='--management.endpoints.web.exposure.include=health,info,prometheus'
```

Batch는 기본 설정에서 Prometheus endpoint를 노출한다.

```bash
cd batch
./gradlew bootRun
```

DB와 Redis 등 애플리케이션 필수 의존성과 환경변수는 각 모듈 README에 따라 먼저
준비한다. endpoint는 다음 요청으로 확인한다.

```bash
curl --fail http://localhost:8080/actuator/prometheus
curl --fail http://localhost:8081/actuator/prometheus
```

응답이 `404`이면 endpoint 노출 설정을 확인한다. 연결이 거부되면 애플리케이션 기동
여부와 포트를 확인한다. `401` 또는 `403`이면 배포 환경의 관리자 인증 정책에 따라
Prometheus 수집 계정을 설정한다.

## 3. Prometheus scrape 설정

Prometheus가 애플리케이션과 같은 호스트에서 실행될 때의 최소 설정 예시는 다음과 같다.

```yaml
global:
  scrape_interval: 15s

scrape_configs:
  - job_name: recommend-food-backend
    metrics_path: /actuator/prometheus
    static_configs:
      - targets:
          - localhost:8080

  - job_name: recommend-food-batch
    metrics_path: /actuator/prometheus
    static_configs:
      - targets:
          - localhost:8081
```

Prometheus를 Docker에서 실행하고 애플리케이션을 호스트에서 실행한다면 macOS와
Windows에서는 target host로 `host.docker.internal`을 사용한다.

```yaml
static_configs:
  - targets:
      - host.docker.internal:8080
      - host.docker.internal:8081
```

Linux Docker에서는 컨테이너에 host gateway를 명시하거나 애플리케이션과 Prometheus를
같은 Docker network에 배치한다. 운영 환경에서는 `localhost` 대신 서비스 DNS와 실제
관리 포트를 사용한다.

설정 파일이 `prometheus.yml`이라면 설치된 Prometheus를 다음과 같이 실행할 수 있다.

```bash
prometheus --config.file=prometheus.yml
```

## 4. Prometheus UI 접속

기본 주소는 `http://localhost:9090`이다.

1. `http://localhost:9090/targets`에서 Backend와 Batch target이 `UP`인지 확인한다.
2. `http://localhost:9090/graph`에서 PromQL을 입력한다.
3. `job`과 `application` label이 예상대로 연결되는지 확인한다.

데이터 수명주기 지표의 확인 예시는 다음과 같다.

```promql
sum by (data_type) (recommend_food_data_lifecycle_deleted_total)
```

```promql
sum by (operation) (rate(recommend_food_data_lifecycle_failures_total[10m]))
```

```promql
recommend_food_data_lifecycle_last_success_timestamp_seconds
```

Micrometer와 Prometheus registry 버전에 따라 단위 suffix가 달라질 수 있다. 쿼리 결과가
없다면 `/actuator/prometheus` 응답에서 `recommend_food_data_lifecycle`로 검색해 실제
노출 이름을 확인한다. 삭제·생략 지표는 해당 작업이 한 번 이상 실행된 뒤 나타난다.

## 5. Grafana datasource 연결

Grafana 기본 접속 주소는 `http://localhost:3000`이다. 초기 관리자 계정과 비밀번호는
설치 방식 또는 조직 정책을 따른다.

1. Grafana에 관리자 권한으로 로그인한다.
2. `Connections` → `Data sources` → `Add data source`로 이동한다.
3. `Prometheus`를 선택한다.
4. Prometheus URL을 입력하고 `Save & test`를 실행한다.

실행 위치별 URL 예시는 다음과 같다.

| 실행 구성 | Grafana에 입력할 Prometheus URL |
| --- | --- |
| 둘 다 호스트에서 실행 | `http://localhost:9090` |
| 같은 Docker network | `http://prometheus:9090` |
| Grafana는 Docker, Prometheus는 호스트 | `http://host.docker.internal:9090` |

브라우저에서 접속 가능한 URL이 아니라 **Grafana 서버가 접근할 수 있는 URL**을 입력해야
한다.

## 6. 대시보드 import

개인화 추천 대시보드는
[`grafana-personalized-recommendation-dashboard.json`](grafana-personalized-recommendation-dashboard.json)에
정의되어 있다.

1. Grafana에서 `Dashboards` → `New` → `Import`로 이동한다.
2. JSON 파일을 업로드하거나 내용을 붙여 넣는다.
3. `${DS_PROMETHEUS}` 항목에 앞에서 등록한 Prometheus datasource를 선택한다.
4. import 후 조회 시간 범위와 새로고침 주기를 확인한다.
5. 패널에 데이터가 없으면 동일 PromQL을 Prometheus UI에서 먼저 실행한다.

현재 JSON 대시보드는 개인화 추천 요청·지연·캐시 지표와 함께 보존 배치의 마지막 성공
경과 시간, 연속 실패·삭제 차단, 삭제 대상 적체와 삭제 처리량 패널을 제공한다.

## 7. 알림 규칙 연결

개인화 추천 알림 규칙은
[`prometheus-personalized-recommendation-alerts.yml`](prometheus-personalized-recommendation-alerts.yml)에
정의되어 있다. Prometheus 설정의 `rule_files`에 파일 경로를 추가한다.

```yaml
rule_files:
  - /absolute/path/prometheus-personalized-recommendation-alerts.yml
```

적용 전 Prometheus 설치 경로의 `promtool`로 설정과 규칙을 검증한다.

```bash
promtool check config prometheus.yml
promtool check rules /absolute/path/prometheus-personalized-recommendation-alerts.yml
```

검증 후 Prometheus를 reload하거나 재기동하고 `http://localhost:9090/rules`에서 규칙의
로드 상태를 확인한다.

## 8. 보안과 운영 주의사항

- Actuator endpoint와 Prometheus·Grafana UI를 공용 인터넷에 직접 노출하지 않는다.
- 운영 환경에서는 관리자 네트워크, VPN, 방화벽과 인증 계층으로 접근을 제한한다.
- 회원 ID, 검색어, 검색 조건과 정책 버전을 metric tag로 추가하지 않는다.
- target이 `DOWN`이면 Prometheus 화면의 오류 메시지, 애플리케이션 health, 네트워크와
  인증 설정 순서로 확인한다.
- 마지막 성공 시각이 갱신되지 않으면 Batch 실행 상태, 실패 counter와 애플리케이션 로그를
  함께 확인한다.
