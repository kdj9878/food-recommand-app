# Flyway migration

`V1__initial_schema.sql`은 빈 MySQL 8.4 데이터베이스에 Backend·Batch JPA 테이블과
Spring Batch 메타데이터 테이블을 생성한다. 새 스키마 변경은
`V2__description.sql`부터 추가하며, 이미 적용한 migration 파일은 수정하지 않는다.

기존 데이터가 있는 운영 DB에서는 첫 Backend 기동 시 `baseline-on-migrate`가
현재 스키마를 버전 `1`로 등록하고 V1 실행을 건너뛴다. 빈 DB에서는 V1을 적용한
후 Hibernate `ddl-auto=validate`로 엔티티 매핑과 스키마의 일치 여부를 검증한다.
