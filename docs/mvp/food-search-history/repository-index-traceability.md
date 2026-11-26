# 검색 이력 Repository 인덱스 추적성

## 목적

검색 이력 Repository의 주요 조회·삭제 조건과 이를 지원하는 엔티티 인덱스를 연결한다.
아래 인덱스 이름은 공통 모듈의 `@Table(indexes)` 또는 유일성 제약 이름을 기준으로
하며, 초기 DDL은 `V1__initial_schema.sql`에 포함되어 있다. 이후 운영 DB 변경은
새 버전의 Flyway 마이그레이션으로 반영한다.

인덱스는 쿼리 사용을 강제하지 않는다. 운영 반영 후 데이터 분포를 반영한 `EXPLAIN`으로
실제 실행 계획을 확인해야 한다.

## Backend 조회와 삭제

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `FoodSearchSessionRepository.findByIdAndMemberId` | `id`, `member_id` | PK, `uk_food_search_session_id_member` |
| `FoodSelectionEventRepository.findByMemberIdAndEventId` | `member_id`, `event_id` | `uk_food_selection_event_member_event` |
| `FoodSelectionEventRepository.findLatestSelections`의 검색 선택 구간 | `member_id`, `food_id`, `occurred_at` | `idx_food_selection_event_member_food_occurred` |
| `FoodSelectionEventRepository.findLatestSelections`의 추천 선택 구간 | `member_id`, `food_id`, `selected_at` | `idx_food_recommendation_exposure_member_food_selected` |
| 추천 노출 선택 대상 조회 | `exposure_id`, `position` 및 소유권 확인 | `uk_food_recommendation_exposure_position` |
| 추천 선택 멱등 조회 | `member_id`, `selection_event_id` | `uk_food_recommendation_selection_member_event` |
| 회원별 선호도 조회·삭제 | `member_id`, `policy_version` | `idx_food_search_preference_member_policy` |
| 정책별 집계 상태 조회 | `policy_version`, `calculated_at` | `idx_food_search_preference_policy_calculated` |
| 회원 추천 이벤트 삭제 | `member_id` | `idx_food_recommendation_exposure_member_time` |
| 회원 선택 이벤트 삭제 | `member_id` | `idx_food_selection_event_member_occurred` |
| 회원 검색 세션 삭제 | `member_id` | `idx_food_search_session_member_searched` |

## Batch 집계와 보존 삭제

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| 검색 세션 보존 대상 조회 | `searched_at`, `id` | `idx_food_search_session_retention` |
| 회원별 검색 집계 대상 조회 | `member_id`, `searched_at`, `id` | `idx_food_search_session_member_searched` |
| 선택 이벤트 보존 대상 조회 | `occurred_at`, `id` | `idx_food_selection_event_retention` |
| 회원별 선택 집계 대상 조회 | `member_id`, `occurred_at`, `id` | `idx_food_selection_event_member_occurred` |
| 추천 노출 보존 대상 조회 | `exposed_at`, `id` | `idx_food_recommendation_exposure_retention` |
| 유형·정책별 추천 품질 집계 | `policy_version`, `recommendation_type`, `exposed_at` | `idx_food_recommendation_exposure_quality` |
| 회원별 추천 선택 집계 | `member_id`, `selected_at`, `id` | `idx_food_recommendation_exposure_member_selected` |
| 회원별 선호도 교체 | `member_id`, `policy_version` | `idx_food_search_preference_member_policy` |
| 집계 품질 검증 | `policy_version`, `calculated_at`, `member_id` | `idx_food_search_preference_policy_calculated` |
| 집계 실행 멱등 조회 | `policy_version`, `calculated_at` | `uk_food_search_preference_aggregation_run` |
| 집계 완료 여부 조회 | `policy_version`, `status`, `calculated_at` | `idx_food_search_preference_aggregation_run_policy_status` |
| 집계 실행 보존 조회 | `status`, `calculated_at` | `idx_food_search_preference_aggregation_run_retention` |
| 추천 품질 결과 조회·교체 | `aggregation_date`, `policy_version`, `recommendation_type` | `uk_food_recommendation_quality_date_policy_type` |
| 추천 품질 결과 보존 조회 | `aggregation_date`, `policy_version`, `id` | `idx_food_recommendation_quality_retention` |

## 변경 규칙

Repository의 조건이나 정렬을 변경할 때 다음 항목을 함께 확인한다.

1. 조건의 선두 컬럼과 정렬 순서가 기존 인덱스로 지원되는지 확인
2. 인덱스가 추가·변경되면 공통 모듈의 `SearchHistoryIndexMappingTest` 갱신
3. 이 문서의 Repository와 인덱스 연결 갱신
4. 운영 인덱스 변경을 위한 새 버전의 Flyway 마이그레이션 추가
5. 운영 반영 전 실제 DB 데이터에 대해 `EXPLAIN` 확인

전체 테이블 스캔을 의도한 품질 통계 쿼리는 데이터 증가량과 실행 주기를 함께 기록하고,
운영 실행 시간이 기준을 넘을 때 별도 요약 테이블이나 추가 인덱스를 검토한다.
