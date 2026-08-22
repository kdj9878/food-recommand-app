# 검색 이력 참조 무결성 정책

## 목적

검색·추천 행동 데이터가 존재하지 않는 회원, 검색 세션 또는 음식을 참조하지 않도록
외래키와 삭제 책임을 정의한다. JPA 엔티티는 scalar ID 구조를 유지하며 연관관계를
추가하지 않는다.

## 외래키 계약

마이그레이션을 최종 작성할 때 아래 외래키를 `ON DELETE RESTRICT`로 추가한다.

| 자식 테이블과 컬럼 | 참조 대상 | 삭제 정책 |
| --- | --- | --- |
| `food_search_sessions.member_id` | 회원 PK | `RESTRICT` |
| `food_selection_events.(search_session_id, member_id)` | `food_search_sessions.(id, member_id)` | `RESTRICT` |
| `food_selection_events.member_id` | 회원 PK | `RESTRICT` |
| `food_selection_events.food_id` | `foods.id` | `RESTRICT` |
| `food_recommendation_exposure_events.member_id` | 회원 PK | `RESTRICT` |
| `food_recommendation_exposure_events.food_id` | `foods.id` | `RESTRICT` |
| `food_search_preference_aggregates.member_id` | 회원 PK | `RESTRICT` |

복합 외래키는 선택 이벤트의 회원과 검색 세션 소유자가 일치하도록 보장한다.
이를 지원하기 위해 검색 세션의 `(id, member_id)` 유일성 제약과 선택 이벤트의
`(search_session_id, member_id)` 인덱스를 유지한다.

## 삭제 책임

회원 탈퇴는 애플리케이션이 다음 순서로 처리한다.

1. 추천 노출·선택 이벤트
2. 검색 결과 선택 이벤트
3. 검색 선호도 집계
4. 검색 세션
5. 회원

보존 배치는 추천 노출 이벤트, 검색 결과 선택 이벤트, 검색 세션 순서로 chunk 삭제한다.
DB의 `RESTRICT` 정책은 순서가 잘못된 삭제를 거부하는 안전장치로 사용한다.

## 음식 삭제

행동 이벤트가 참조하는 음식은 물리 삭제하지 않고 비활성화 또는 논리 삭제한다.
불가피하게 물리 삭제할 때는 관련 이벤트 보존·익명화 요구를 먼저 검토하고 별도
정리 절차를 수행한다.

## 마이그레이션 전 검증

- 존재하지 않는 회원을 참조하는 데이터가 없는지 확인
- 존재하지 않는 검색 세션을 참조하는 선택 이벤트가 없는지 확인
- 선택 이벤트 회원과 검색 세션 회원이 다른 데이터가 없는지 확인
- 존재하지 않는 음식을 참조하는 노출·선택 이벤트가 없는지 확인
- 외래키를 지원하는 인덱스가 실제 스키마에 존재하는지 확인

외래키 DDL과 기존 데이터 정리 쿼리는 전체 마이그레이션 파일을 작성하는 단계에서
추가한다.

Repository 쿼리와 지원 인덱스의 연결은
[검색 이력 Repository 인덱스 추적성](repository-index-traceability.md)에서 관리한다.
