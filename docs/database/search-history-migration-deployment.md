# 검색 이력 마이그레이션·배포 절차

## 목적과 현재 상태

검색 이력, 추천 이벤트, 선호도 집계, 보존 배치 스키마를 운영 DB에 안전하게
반영하기 위한 순서를 정의한다.

검색 이력 관련 초기 테이블·제약·인덱스는 Backend의
`V1__initial_schema.sql`에 포함되어 있다. 이후 스키마 변경은 새 버전의 Flyway
마이그레이션으로 추가하며 이미 적용한 파일은 수정하지 않는다. 로컬의
`ddl-auto: update` 결과는 운영 마이그레이션을 대신하지 않는다.

운영 프로파일은 Backend 기동 시 Flyway를 실행한 뒤 Hibernate `validate`로 검증한다.
빈 DB는 V1부터 적용하며, 기존 스키마가 있는 DB의 baseline은 V1을 실행하지 않으므로
기존 테이블·제약·인덱스의 일치 여부를 별도로 확인한다. 공통 배포 절차는
[서버 배포 파이프라인](../server-deployment-pipeline.md#7-기존-mysql-백업-및-flyway-기준선-준비)을 따른다.

## 배포 전 점검

1. 적용할 Flyway 버전과 backend, batch, common-module의 스키마 요구사항을 확인한다.
2. [Repository 인덱스 추적성](repository-index-traceability.md)과 실제 조회 조건을 대조한다.
3. [참조 무결성 정책](../mvp/food-search-history/referential-integrity-policy.md)과 외래 키 삭제 정책을 대조한다.
4. 기존 데이터에서 고아 회원·음식·검색 세션 참조와 세션 소유권 불일치를 조회한다.
5. 운영 DB 백업과 복구 절차를 확인한다.
6. 마이그레이션 중 집계·보존 스케줄러가 실행되지 않도록 실행 계획을 정한다.

## 스키마 검증 기준

적용할 마이그레이션과 기존 DB에서 이벤트 멱등 키, 집계 실행 키의 고유 제약,
보존 삭제·회원별 조회·후보 점수 계산 인덱스를 확인한다.

검색 선택 이벤트의 `(search_session_id, member_id)`는 검색 세션의 `(id, member_id)`와
연결해 다른 회원의 세션을 참조하지 못하게 한다. 삭제 정책은 명시적인 서비스 삭제
순서를 유지하며 예기치 않은 연쇄 삭제가 발생하지 않도록 `RESTRICT`를 기본으로 한다.

## 권장 배포 순서

1. DB 백업, 데이터 사전 점검, 스케줄러 중지 여부를 확인한다.
2. 적용 대상 마이그레이션을 운영과 같은 MySQL 환경에서 먼저 검증한다.
3. production 설정의 `ddl-auto: validate`로 backend를 기동하고 health check와 검색·추천 API smoke test를 수행한다.
4. Job 자동 실행을 비활성화한 상태에서 batch를 `ddl-auto: validate`로 기동한다.
5. backend와 batch를 배포하되 보존 Job은 아직 활성화하지 않는다.
6. 앱을 배포하고 확정 검색, 검색 선택 큐, 추천 노출·선택 전송을 확인한다.
7. 검색 선호도 집계를 실행해 완료 상태와 현재 점수 정책 버전 결과를 확인한다.
8. 보존 Job을 활성화하고 최초 실행의 삭제·생략·실패·처리 시간 지표를 확인한다.
9. Prometheus 대상과 알림 규칙을 확인하고 Grafana 대시보드에서 적체 및 마지막 성공 시각을 확인한다.

`ddl-auto: validate`는 엔티티와 기본 테이블·컬럼 매핑 확인에 사용한다. 인덱스,
외래 키, 고유 제약조건과 실행 계획까지 모두 보장하지 않으므로 마이그레이션 검토,
MySQL 메타데이터 조회, 주요 쿼리의 `EXPLAIN`을 별도로 수행한다.

## 배포 승인 조건

- 마이그레이션을 빈 DB와 운영 스냅샷 복제 DB에 각각 적용할 수 있음
- backend와 batch가 production 설정의 `validate`로 기동됨
- 검색 세션 소유권 및 이벤트 멱등 제약조건이 실제 MySQL에서 거부 동작을 보임
- 주요 Repository 조회가 의도한 인덱스를 사용함
- 선호도 집계 실행 상태가 완료되기 전 원본 삭제가 차단됨
- 회원 ID가 metric tag나 검색어 원문 로그에 포함되지 않음
- Prometheus 규칙 검증과 Grafana 패널 확인을 완료함

## 롤백 원칙

- 이상 발생 시 보존 Job을 가장 먼저 중지한다.
- 애플리케이션 버전을 먼저 롤백하고 추가형 스키마는 즉시 제거하지 않는다.
- 이전 버전이 참조할 수 있는 컬럼과 인덱스는 모든 구버전 인스턴스 종료 전 삭제하지 않는다.
- 데이터 삭제가 포함된 down migration은 자동 실행하지 않는다.
- 활성 정책 버전과 롤백 보호 버전의 품질 집계는 보존한다.
- DB 복원은 데이터 정합성을 애플리케이션 롤백만으로 회복할 수 없을 때 사용한다.

## 관련 문서

- [이벤트 및 보존 정책](../mvp/food-search-history/event-retention-policy.md)
- [Repository 인덱스 추적성](repository-index-traceability.md)
- [참조 무결성 정책](../mvp/food-search-history/referential-integrity-policy.md)
- [Prometheus·Grafana 운영 가이드](../mvp/food-search-history/monitoring-access-guide.md)
