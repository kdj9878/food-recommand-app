# 검색 이력 기반 추천 운영 정책

> 전체 구조와 구성 요소 사이의 연결은 [추천 개요](recommendation-overview.md)와
> [추천 데이터 흐름](recommendation-data-flow.md)을 먼저 참고한다.

## 1. 목적과 적용 범위

이 문서는 검색 이력 기반 개인화 추천 API의 가용성, 정책 버전, 캐시 정합성,
fallback, 관측 및 변경 절차를 정의한다. 점수 계산식은
[음식 검색 이력 기반 추천 점수 정책](recommendation-scoring-policy.md)을 따른다.

적용 API는 `GET /api/foods/recommendations`이다.

- 인증 헤더가 없으면 기존 무작위 추천을 반환한다.
- 유효한 인증 헤더가 있으면 검색 이력 기반 개인화 추천을 시도한다.
- 인증 헤더가 전달됐지만 유효하지 않으면 개인화 fallback을 적용하지 않고 인증 오류를 반환한다.

## 2. 요청 처리 원칙

개인화 추천 요청은 다음 순서로 처리한다.

1. 요청한 `limit`과 필터에 맞춰 ID 구간 기반 후보군을 조회한다.
2. 후보가 없으면 검색 선호도 저장소에 접근하지 않고 빈 목록을 반환한다.
3. 회원과 정책 버전으로 검색 선호도를 Redis에서 한 번 조회한다.
4. Redis cache miss 또는 Redis 장애 시 DB 집계 결과를 조회한다.
5. 모든 후보에 같은 선호도 스냅샷을 적용한다.
6. 검색 점수에서 최근 선택 감점을 차감한다.
7. 점수 내림차순, 음식 ID 오름차순으로 정렬해 상위 `limit`개를 반환한다.

후보별로 Redis나 DB를 반복 조회하지 않는다.

### 2.1 후보 조회 최적화

개인화 추천 후보 조회에서는 전체 결과에 `ORDER BY RAND()`를 적용하지 않는다.

1. 필터에 일치하는 후보 개수를 조회한다.
2. ID 오름차순 결과에서 읽을 시작 위치를 무작위로 선택한다.
3. `limit × candidate-pool-multiplier` 범위의 후보 ID만 조회한다.
4. 선택한 ID의 음식과 태그를 fetch join 한 번으로 조회한다.
5. Repository 반환 순서와 관계없이 최초 후보 ID 순서를 복원한다.

후보가 없으면 ID 및 태그 조회를 생략한다. 후보가 요청 범위보다 적으면 시작 위치를
`0`으로 고정하여 모든 후보를 사용한다. 이 방식은 전체 테이블 랜덤 정렬과 후보별 태그
지연 조회를 제거하는 대신, 무작위성이 연속된 ID 구간 단위로 적용된다.

필터와 ID 정렬을 함께 지원하기 위해 `foods` 테이블에 다음 인덱스를 사용한다.

- `(cuisine_type, id)`
- `(category, id)`
- `(cuisine_type, category, id)`

## 3. 장애 및 fallback 정책

| 상황 | 처리 |
| --- | --- |
| 개인화 기능 비활성화 | 기존 무작위 추천 반환 |
| 검색 선호도 Redis cache miss | DB 집계 결과 조회 후 Redis 복구 |
| Redis 조회 또는 저장 장애 | DB 집계 결과로 추천 계속 |
| 집계 결과 없음 | 모든 검색 선호도 점수를 0으로 계산 |
| 후보 없음 | 빈 목록 반환, 선호도 조회 생략 |
| DB 집계 조회 또는 점수 계산 실패 | `fallback-enabled=true`이면 이미 조회한 후보 순서로 반환 |
| fallback 비활성화 상태의 점수 계산 실패 | `500 Internal Server Error` |
| 유효하지 않은 인증 토큰 | `401 Unauthorized`, 무작위 추천으로 우회하지 않음 |

fallback은 같은 요청에서 이미 조회한 후보를 사용한다. 장애 시 후보 DB를 다시 조회하지 않는다.

## 4. 운영 설정

| 환경변수 | 기본값 | 설명 |
| --- | ---: | --- |
| `FOOD_PERSONALIZED_RECOMMENDATION_ENABLED` | `true` | 개인화 추천 활성화 스위치 |
| `FOOD_PERSONALIZED_FALLBACK_ENABLED` | `true` | 점수 계산 실패 시 기존 후보 반환 여부 |
| `FOOD_PERSONALIZED_CANDIDATE_POOL_MULTIPLIER` | `5` | 최종 반환 개수 대비 후보군 배수 |
| `FOOD_SEARCH_SCORE_POLICY_VERSION` | `v1` | API가 조회할 집계 정책 버전 |
| `FOOD_SEARCH_POLICY_TRANSITION_VALIDATION_ENABLED` | `false` | API 시작 시 정책 전환 준비 상태 검증 여부 |
| `FOOD_SEARCH_POLICY_MINIMUM_MEMBER_COUNT` | `1` | 새 정책으로 집계되어야 하는 최소 고유 회원 수 |
| `FOOD_SEARCH_POLICY_MAXIMUM_AGGREGATE_AGE` | `2d` | 새 정책의 최신 집계 결과에 허용할 최대 경과 시간 |
| `FOOD_SEARCH_PREFERENCE_CACHE_TTL` | `30m` | 검색 선호도 Redis 캐시 TTL |
| `FOOD_SEARCH_REPEAT_DECAY_WINDOW` | `1d` | 동일 조건 반복 검색 감쇠 시간 창 |
| `FOOD_SEARCH_REPEAT_DECAY_RATE` | `0.5` | 반복 횟수마다 적용할 기여도 감쇠율 |
| `FOOD_SEARCH_SELECTION_BEHAVIOR_WEIGHT` | `6.0` | 검색 결과 음식 선택 기본 점수 |
| `FOOD_RECOMMENDATION_SELECTION_BEHAVIOR_WEIGHT` | `8.0` | 추천 결과 음식 선택 기본 점수 |

API와 배치는 같은 `FOOD_SEARCH_SCORE_POLICY_VERSION`을 사용해야 한다. 버전이 다르면
API에서 집계 결과를 찾지 못해 검색 점수가 모두 0이 될 수 있다.

후보군 배수는 1 이상이어야 한다. 값을 높이면 개인화 선택 폭이 넓어지지만 음식 및 태그
조회량과 점수 계산량도 함께 증가한다.

## 5. 캐시 정합성과 갱신 지연

- DB의 집계 결과가 기준 데이터이다.
- Redis는 읽기 성능을 위한 cache-aside 계층이다.
- 배치는 회원별 DB 집계 트랜잭션이 커밋된 뒤 동일 회원·정책 버전의 Redis 키를 삭제한다.
- 다음 추천 요청은 cache miss를 통해 최신 DB 집계 결과를 조회하고 Redis를 다시 채운다.
- Redis 무효화 실패는 이미 커밋된 DB 집계 결과를 롤백하거나 배치를 실패시키지 않는다.
- 무효화에 실패한 캐시는 기본 30분 TTL이 만료된 뒤 최신 값으로 복구된다.

## 6. 로그 및 관측 기준

운영 로그에 검색어 원문, 선호 조건 전체 또는 회원 식별자를 기록하지 않는다.

- 정상 개인화 완료: `DEBUG`, 후보 수와 반환 수
- 기능 비활성화 fallback: `DEBUG`
- 점수 계산 실패 fallback: `WARN`, 후보 수와 예외 종류
- 인증 실패: 공통 인증 실패 정책 적용

다음 지표를 운영 대시보드에서 관찰한다.

- `recommend.food.recommendation.requests`의 `result` 태그
  (`common_unauthenticated`, `common_no_consent`, `personalized_success`, `empty`, `disabled_fallback`,
  `failure_fallback`, `failure`)
- `recommend.food.recommendation.duration`의 결과별 처리 시간
- `recommend.food.recommendation.candidates`의 결과별 평가 후보 수
- `recommend.food.recommendation.results`의 결과별 반환 음식 수
- `recommend.food.search.preference.cache.requests`의 `result` 태그
  (`hit`, `miss`, `read_failure`, `write_failure`)
- `recommend.food.history.consent.blocked.events`의 `event_type` 태그
  (`food_search`, `search_result_selection`, `recommendation_exposure`,
  `recommendation_selection`)
- `recommend.food.history.consent.withdrawal.cleanup`의 `result` 태그
  (`success`, `failure`)
- 정책 버전별 집계 결과 보유 회원 수
- 개인화 적용 전후 선택률과 추천 다양성

회원 ID, 검색 조건, 정책 버전처럼 값의 종류가 계속 늘어나는 정보는 metric tag에 넣지 않는다.
Prometheus 지표명은 위 Micrometer 이름의 `.`이 `_`로 변환되고 counter에는 `_total`,
timer histogram에는 `_seconds_bucket`이 붙는다.

### 6.1 초기 알림 기준

다음 기준은 최근 10분간 관련 요청이 100건 이상일 때만 평가한다. 낮은 트래픽에서
단일 장애나 배포 직후 cold cache가 과도한 알림으로 이어지는 것을 방지하기 위함이다.

| 심각도 | 알림 | 기준 | 지속 시간 | 일차 대응 |
| --- | --- | --- | --- | --- |
| critical | 개인화 추천 실패율 증가 | `failure` 비율 1% 초과 | 10분 | 오류 로그와 DB/Redis 의존성 확인, 필요 시 개인화 비활성화 |
| warning | 점수 계산 fallback 증가 | `failure_fallback` 비율 5% 초과 | 10분 | 검색 선호도 조회와 점수 계산 오류 확인 |
| warning | 개인화 추천 지연 증가 | p95 처리 시간 500ms 초과 | 10분 | 후보 조회 쿼리, DB pool, Redis 지연 확인 |
| warning | 검색 선호도 캐시 장애 증가 | `read_failure`와 `write_failure` 비율 합계 5% 초과 | 10분 | Redis 연결, timeout, 메모리 상태 확인 |
| warning | 검색 선호도 캐시 hit율 저하 | hit율 70% 미만 | 15분 | TTL, 배치 무효화 빈도와 key 분포 확인 |
| warning | 미동의 차단 이벤트 급증 | 최근 10분 합계 1,000건 이상 | 10분 | 이벤트 유형과 앱·서버 동의 상태 동기화 확인 |
| critical | 철회 데이터 정리 실패 | 최근 10분 실패 1건 이상 | 1분 | DB 삭제와 Redis 무효화 확인 후 요청 재시도 점검 |

실행 가능한 Prometheus 규칙은
[`prometheus-personalized-recommendation-alerts.yml`](prometheus-personalized-recommendation-alerts.yml)에
정의한다. 운영 트래픽 기준선이 확보되면 임계값을 재조정한다.

### 6.2 데이터 수명주기 지표

검색 이력 원본과 추천 품질 집계 보존 배치는 다음 지표를 제공한다.

| Micrometer 지표 | 태그 | 설명 |
| --- | --- | --- |
| `recommend.food.data.lifecycle.deleted` | `data_type` | 원본·집계 유형별 삭제 행 수 |
| `recommend.food.data.lifecycle.skipped` | `operation`, `reason` | 집계 미완료 등으로 삭제를 생략한 횟수 |
| `recommend.food.data.lifecycle.last.success.timestamp` | `operation` | 마지막 성공 Unix 시각(초) |
| `recommend.food.data.lifecycle.duration` | `operation`, `result` | 성공·생략·실패별 처리 시간 |
| `recommend.food.data.lifecycle.failures` | `operation` | 보존 작업 실패 횟수 |
| `recommend.food.data.lifecycle.consecutive.failures` | `operation` | 성공 시 0으로 초기화되는 연속 실패 횟수 |
| `recommend.food.data.lifecycle.backlog` | `data_type` | 보존 기간이 지나 삭제 대상이 된 행 수 |

`operation`은 `search_history_retention` 또는
`recommendation_quality_retention`처럼 고정된 값만 사용한다. `data_type`도 원본·집계
테이블 종류로 제한한다. 회원 ID, 검색 조건, 정책 버전은 metric tag에 포함하지 않는다.

마지막 성공 시각은 삭제 건수가 0건이어도 보존 작업이 정상 완료되면 갱신한다. 집계
미완료로 검색 이력 삭제를 생략한 경우에는 성공 시각을 갱신하지 않고 생략 지표만 기록한다.

보존 배치 알림은 다음 초기 기준을 사용한다.

| 심각도 | 알림 | 기준 | 지속 시간 |
| --- | --- | --- | --- |
| critical | 보존 배치 장기 미실행 | 마지막 성공 이후 26시간 초과 | 30분 |
| critical | 보존 배치 연속 실패 | 동일 작업 3회 이상 연속 실패 | 5분 |
| warning | 검색 이력 삭제 차단 | 집계 미완료 생략이 48시간 동안 2회 이상 | 10분 |
| warning | 검색 이력 원본 적체 | 만료된 원본 합계 100,000건 초과 | 30분 |
| warning | 추천 품질 집계 적체 | 만료된 비보호 집계 10,000건 초과 | 30분 |

적체 임계값은 초기값이며 운영 데이터 증가율과 정상 삭제 처리량을 확보한 뒤 조정한다.

관리자 인증과 지표 저장소가 준비되기 전까지 별도 운영 지표 API를 외부에 노출하지 않는다.
Prometheus와 Grafana의 접속 및 설정 절차는
[Prometheus·Grafana 운영 접속 가이드](monitoring-access-guide.md)를 따른다.

## 7. 배포와 정책 변경 절차

1. 배치의 `FOOD_SEARCH_SCORE_POLICY_VERSION`만 새 버전으로 변경해 집계를 먼저 생성한다.
2. 집계 대상 회원 수를 기준으로 `FOOD_SEARCH_POLICY_MINIMUM_MEMBER_COUNT`를 정하고,
   배치 주기를 고려해 `FOOD_SEARCH_POLICY_MAXIMUM_AGGREGATE_AGE`를 정한다.
3. 전환 검증용 API 인스턴스에 새 `FOOD_SEARCH_SCORE_POLICY_VERSION`과
   `FOOD_SEARCH_POLICY_TRANSITION_VALIDATION_ENABLED=true`를 적용한다.
4. API가 정상 기동되어 최소 집계 회원 수와 최신성 검증을 통과했는지 확인한다.
   기준 미달이면 API는 기동에 실패하며 추천 트래픽을 받지 않는다.
5. 검증을 통과한 설정으로 API를 점진 배포한다. 일반 재기동에서 DB 상태에 의해
   불필요하게 기동이 차단되지 않도록 전환 완료 후 검증 플래그를 다시 `false`로 둔다.
6. fallback 비율, 응답 시간과 추천 품질을 확인한다.
7. 문제가 있으면 API 정책 버전을 이전 값으로 되돌리거나 개인화 기능을 비활성화한다.

점수 가중치, 반감기, 최근 선택 감점 구간을 변경할 때 기존 정책 버전의 집계를 덮어쓰지 않는다.
최소 회원 수 검증은 집계 row 수가 아니라 중복을 제거한 회원 수를 사용한다. 동일 회원에게
여러 선호 조건이 생성되어도 전환 준비율을 과대평가하지 않는다.
