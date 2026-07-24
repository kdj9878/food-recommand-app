# 검색 이력 API

`searchhistory` 모듈의 HTTP API는 아직 구현되지 않았다.

현재 구현된 범위:

- 확정 검색 세션 엔티티
- 검색어와 필터 코드 정규화
- 검색 조건 SHA-256 지문
- 회원별 최근 동일 검색 조회용 커스텀 Repository

예정된 검색 세션 저장 API와 이벤트 규칙은 [검색 이력 이벤트 및 보존 정책](../../food-search-history/event-retention-policy.md)을 따른다. API가 구현되기 전에는 이 문서에 요청 및 응답 계약을 확정된 명세로 추가하지 않는다.
