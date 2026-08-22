# 개인화 추천 운영 플레이북

## 1. 목적

이 문서는 검색 점수 정책 배포, 추천 품질 확인, rollback과 장애 대응 때 운영자가
실행할 순서를 정의한다. 점수 수식은 [추천 점수 정책](recommendation-scoring-policy.md),
알림 임계값은 [추천 운영 정책](recommendation-operation-policy.md)을 따른다.

## 2. 변경 전 체크리스트

1. 새 정책 버전이 기존 버전과 다른지 확인한다.
2. 배치와 API에 적용할 환경변수 값을 변경 기록에 남긴다.
3. 검색 세션, 검색 선택, 추천 노출·선택 원본의 최근 적재량을 확인한다.
4. Redis, DB와 배치 Job 상태가 정상인지 확인한다.
5. 이전 정책 버전과 환경변수를 rollback 값으로 보관한다.

점수 정책을 변경하면서 기존 버전의 집계를 덮어쓰지 않는다.

## 3. 정책 버전 전환

### 3.1 새 집계 생성

배치에만 새 `FOOD_SEARCH_SCORE_POLICY_VERSION`을 적용하고
`foodSearchPreferenceAggregationJob`을 실행한다.

완료 후 다음을 확인한다.

- Job 상태가 `COMPLETED`이다.
- 집계 품질 로그의 `memberCoverage`가 설정 기준 이상이다.
- `invalidScoreCount`가 `0`이다.
- 새 정책 버전의 점수 분포가 이전 버전과 비교해 급격하게 치우치지 않았다.

### 3.2 전환용 API 검증

전환용 인스턴스에 다음 값을 적용한다.

```text
FOOD_SEARCH_SCORE_POLICY_VERSION={새 버전}
FOOD_SEARCH_POLICY_TRANSITION_VALIDATION_ENABLED=true
FOOD_SEARCH_POLICY_MINIMUM_MEMBER_COUNT={예상 최소 회원 수}
FOOD_SEARCH_POLICY_MAXIMUM_AGGREGATE_AGE={배치 주기를 포함한 허용 시간}
```

인스턴스가 기동되면 `recommend.food.search.preference.policy.validation`의
`result=success`와 집계 회원 수 및 최신 집계 경과 시간을 확인한다. 기준 미달이면
인스턴스는 기동에 실패하므로 트래픽에 연결하지 않는다.

### 3.3 점진 배포

1. 소량의 API 인스턴스에 새 버전을 적용한다.
2. 최소 한 알림 평가 구간 동안 실패율, fallback, p95 지연과 캐시 hit율을 확인한다.
3. 추천 선택률, 평균 선택 위치와 반복 노출률을 이전 정책과 비교한다.
4. 이상이 없으면 전체 인스턴스로 확장한다.
5. 전환 완료 후 일반 재기동을 위해 전환 검증 플래그를 `false`로 되돌린다.

## 4. 추천 품질 확인

`foodRecommendationQualityAggregationJob`은 UTC 기준 전날 데이터를 매일 집계한다.

온라인 요청 상태는
[Grafana 개인화 추천 대시보드](grafana-personalized-recommendation-dashboard.json)를
import해 확인한다. import할 때 `${DS_PROMETHEUS}`에 운영 Prometheus datasource를
연결한다. 대시보드의 실패율, fallback 비율, p95와 캐시 지표는
[Prometheus 알림 규칙](prometheus-personalized-recommendation-alerts.yml)과 같은
metric을 사용한다.

Prometheus target 등록, UI 접속과 Grafana datasource·대시보드 import 절차는
[Prometheus·Grafana 운영 접속 가이드](monitoring-access-guide.md)를 따른다.

| 지표 | 해석 | 확인 사항 |
| --- | --- | --- |
| 선택률 | 추천 음식 노출 대비 선택 비율 | 이전 정책 및 비인증 기준선과 비교 |
| 평균 선택 위치 | 선택된 음식의 평균 0 기반 위치 | 상승하면 상위 추천 정확도 저하 가능 |
| 음식 다양성 | 노출 수 대비 고유 음식 수 | 지나치게 낮으면 일부 음식 편중 |
| 반복 노출률 | `1 - 다양성` | 급증하면 후보 폭과 최근 선택 감점 확인 |

하루 단위 결과는 트래픽이 적을 때 크게 흔들릴 수 있으므로 노출 수와 함께 판단한다.

## 5. Rollback

다음 중 하나가 발생하면 rollback을 검토한다.

- 추천 실패율 또는 fallback 알림이 지속된다.
- p95 처리 시간이 기준을 지속적으로 초과한다.
- 선택률이 기준선보다 유의하게 낮아진다.
- 반복 노출률 또는 평균 선택 위치가 급격히 증가한다.
- 새 정책 집계가 품질 기준을 충족하지 못한다.

Rollback 순서:

1. API의 `FOOD_SEARCH_SCORE_POLICY_VERSION`을 이전 버전으로 되돌린다.
2. 즉시 복구가 필요하면 `FOOD_PERSONALIZED_RECOMMENDATION_ENABLED=false`로 전환한다.
3. 이전 버전 Redis 캐시는 버전별 key로 격리되어 있으므로 새 버전 key와 충돌하지 않는다.
4. 실패 원인을 확인할 때까지 새 버전 집계 원본과 품질 결과를 삭제하지 않는다.
5. 수정 정책은 같은 버전을 덮어쓰지 않고 새 버전으로 다시 생성한다.

## 6. 장애 대응

배포 전 검증 절차와 합격 기준은
[개인화 추천 부하 및 장애 복구 검증](personalized-recommendation-load-test.md)을
따른다.

### Redis 장애

- 추천은 DB 집계 결과로 fallback되는지 확인한다.
- `read_failure`, `write_failure`, cache hit율 알림을 확인한다.
- DB 부하가 증가하므로 connection pool과 추천 p95를 함께 본다.
- 복구 후 TTL 또는 다음 요청으로 캐시가 다시 채워지는지 확인한다.

### 검색 선호도 DB 장애

- `failure_fallback`과 `failure` 결과 비율을 확인한다.
- fallback이 활성화되어 있으면 이미 조회한 후보 순서로 응답한다.
- 오류가 지속되면 개인화를 비활성화해 점수 저장소 접근을 차단한다.

### 집계 품질 저하

- 배치의 대상 회원 수와 결과 보유 회원 수를 비교한다.
- 원본 검색과 선택 이벤트 적재 지연을 확인한다.
- 비정상 점수가 있으면 해당 정책 버전의 배포를 중단한다.
- 부분 집계 결과를 활성 정책으로 전환하지 않는다.

### 추천 품질 이벤트 적재 오류

- 추천 응답의 `X-Recommendation-Exposure-Id` 생성 여부를 확인한다.
- 선택 요청의 회원, 노출 ID, 음식 ID와 위치가 응답과 일치하는지 확인한다.
- 같은 `eventId`를 다른 payload에 재사용하지 않았는지 확인한다.
- 적재가 누락된 기간의 품질 지표는 의사결정에서 제외한다.

## 7. 변경 완료 기록

정책 변경마다 다음을 남긴다.

- 이전 버전과 새 버전
- 변경된 기본 점수, 감쇠율, 행동 가중치와 후보 설정
- 집계 실행 시각과 집계 품질 결과
- 점진 배포 시작·종료 시각
- 전후 추천 품질 비교
- rollback 여부와 원인
