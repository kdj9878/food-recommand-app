# Flyway migration

운영 MySQL의 현재 스키마는 Flyway 기준 버전 `1`로 등록한다. 새 스키마 변경은
`V2__description.sql`부터 추가하며, 이미 적용한 migration 파일은 수정하지 않는다.

기존 데이터가 있는 운영 DB에서는 첫 Backend 기동 시 `baseline-on-migrate`가
`flyway_schema_history`를 생성한다. 빈 DB를 새로 구성할 때는 현재 스키마 전체를
별도로 복원한 후 Backend를 기동한다.
