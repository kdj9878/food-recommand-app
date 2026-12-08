# Flyway migration

`V1__initial_schema.sql`은 빈 MySQL 8.4 데이터베이스에 Backend·Batch JPA 테이블과
Spring Batch 메타데이터 테이블을 생성한다. 새 스키마 변경은
`V2__description.sql`부터 추가하며, 이미 적용한 migration 파일은 수정하지 않는다.

`V2__register_2026_09_01_consent_documents.sql`은 공개 URL에 게시된 2026년 9월 1일
시행 문서 여섯 개의 버전 URL과 Markdown 원문 SHA-256을 등록한다. 이 마이그레이션을
운영에 적용할 때 Backend와 Batch의 `HISTORY_USAGE_CONSENT_POLICY_VERSION`을 모두
`2026-09-01`로 배포한다.

`V3__correct_consent_document_effective_at_to_utc.sql`은 한국 서비스 정책의 시행 시각인
`2026-09-01 00:00:00 Asia/Seoul`을 `Instant` 저장 계약에 맞는
`2026-08-31 15:00:00 UTC`로 보정한다. V2가 이미 적용된 환경도 같은 시각에 문서가
활성화되도록 기존 V2 파일을 수정하지 않고 별도 마이그레이션으로 적용한다.

`V4__create_member_apple_credentials.sql`은 Apple authorization code 교환으로 발급된
refresh token의 AEAD 암호문을 회원별 한 건 저장할 `member_apple_credentials` 테이블을
추가한다. GCM authentication tag는 암호문에 포함하고 96-bit IV와 암호화 키 버전을 별도
컬럼에 저장한다. 회원 tombstone이 물리 삭제되면 남아 있는 credential도 함께 삭제된다.

`V5__create_apple_token_revocation_jobs.sql`은 Apple 회원 탈퇴 시 refresh token 철회를
비동기로 재시도할 `apple_token_revocation_jobs` outbox를 추가한다. 회원 탈퇴 트랜잭션에서
credential 암호문을 이 테이블로 옮기며, 성공한 작업은 즉시 삭제하고 재시도 횟수를 소진한
작업은 운영 조사를 위해 `EXHAUSTED` 상태로 보존한다. 탈퇴 후 회원 tombstone이 삭제되어도
철회 작업이 유지되어야 하므로 `member_profiles` 외래 키는 두지 않는다.

`V6__register_2026_11_21_required_consent_documents.sql`은 Apple 로그인을 반영한 2026년 11월
21일 시행 이용약관과 개인정보 처리방침을 새 버전으로 등록한다. 시행 시각은
`2026-11-21 00:00:00 Asia/Seoul`에 해당하는 `2026-11-20 15:00:00 UTC`로 저장한다. 이용약관은
기존 회원 확인 정책 버전도 갱신하고 개인정보 처리방침은 확인 문서이므로 차단형 재동의를
요구하지 않는다. 선택 동의 네 종류의 `2026-09-01` 버전은 내용이 바뀌지 않아 재등록하지 않는다.

`V7__add_apple_credential_key_version_index.sql`은 재암호화 배치가 활성 키와 다른 credential을
키 버전과 회원 ID 순서로 제한 조회하도록 `(key_version, member_id)` 인덱스를 추가한다.

`V8__register_2026_11_21_crash_diagnostics_consent.sql`은 수동 전송·동의 철회 및
GoogleDataTransport 인계 이후 취소 한계를 반영한 오류·진단 선택 동의 새 버전을 등록한다.
시행일은 한국 시간 2026년 11월 21일 0시, 저장 시각은 `2026-11-20 15:00:00 UTC`다.
기존 문서·결정 이력을 수정하지 않으며 선택 동의이므로 필수 재확인 버전은 지정하지 않는다.
기존 9월 문서에 대한 동의가 새 문서의 동의로 자동 승계되지 않으며, 시행 후 앱에서 새 문서에
동의하기 전에는 오류·진단 처리 미동의로 조회된다. 변경하지 않은 이력 활용 동의 버전과
`HISTORY_USAGE_CONSENT_POLICY_VERSION`은 유지한다.

배포 순서는 새 날짜 URL 게시·원문 해시 확인 → V8 적용 → 시행일에 대표 URL 전환이다.
시행 전에는 `legal-site/documents.json`의 새 오류·진단 문서를 `current:false`로 유지한다.
게시된 기존 날짜 URL과 이미 적용한 V2·V6 마이그레이션은 수정하지 않는다.

기존 데이터가 있는 운영 DB에서는 첫 Backend 기동 시 `baseline-on-migrate`가
현재 스키마를 버전 `1`로 등록하고 V1 실행을 건너뛴다. 빈 DB에서는 V1을 적용한
후 Hibernate `ddl-auto=validate`로 엔티티 매핑과 스키마의 일치 여부를 검증한다.

### V9: 미동의 예정 문서의 시행일 보정

`V9__reschedule_unaccepted_legal_documents_to_2026_10_27.sql`은 V6/V8의 11월 예정본
3건을 2026-10-27 버전으로 보정한다. 한국 10월 27일 0시는 UTC `2026-10-26 15:00:00`이다.
동일 ID·제목·필수 여부·생성 시각을 유지하며 버전·시행일·URL·해시와 약관 확인 버전만 변경한다.
9월 문서와 회원 결정 이력, 검색·행동 이력 정책 버전은 변경하지 않는다.

변경 전 예정본 3건·기존 해시 일치·결정 이력 0건·10월 대상 버전 부재를 검사한다.
조건이 다르면 CHECK 위반으로 UPDATE 전에 중단한다. 검증용 임시 테이블을 사용하므로
`CREATE TEMPORARY TABLES` 권한이 필요하지만 영구 테이블·컬럼·인덱스는 추가하지 않는다.
11월 예약 행 자체가 10월 버전으로 바뀌므로 미래 날짜의 재활성화도 없다.
기존 날짜 URL과 원문은 계속 보존한다. 이미 적용한 V6/V8의 내용이나 체크섬은 수정하지 않는다.

10월 날짜 URL·SHA-256 배포 확인 → V9 적용 → 대표 URL·동의 API 확인 순서로 진행한다.
적용 후 동의가 발생했다면 역방향 UPDATE로 원문 의미를 변경하지 말고 후속 버전을 등록한다.
실패한 MySQL migration은 원인과 데이터 무변경을 확인한 뒤 별도 승인하에 repair·재실행한다.

### V12__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V13: 음식 태그 분류 추가

`V13__add_food_tag_group.sql`은 `food_tag_options`에
`group_code VARCHAR(32) NOT NULL DEFAULT 'OTHER'` 컬럼을 추가한다.
기존 태그 코드·이름·음식 연결은 보존하고 알려진 태그의 분류만 초기화한다.
초기 분류 목록에 없는 태그와 분류를 지정하지 않은 신규 태그는 `OTHER`를 사용한다.

허용 분류는 `INGREDIENT`, `MEAL_CHARACTERISTICS`, `COOKING_METHOD`, `FLAVOR`,
`TEXTURE_TEMPERATURE`, `FOOD_FORM`, `SAUCE`, `DINING_CONTEXT`, `OTHER`다.
CHECK 제약은 대소문자를 구분하여 알 수 없는 코드와 소문자 입력을 거부하며 NULL도 허용하지 않는다.
전체 옵션을 기본 키 코드 순으로 조회하므로 별도 인덱스는 추가하지 않는다.

태그 옵션·음식 연결 백업 및 MySQL 8.4 검증 → V13 적용 → 새 Backend 배포 →
관리 웹의 DB 태그 목록 새로고침 순서로 진행한다. 이후 태그 관리에서 분류를 선택·수정하고
음식 추가·수정 화면은 DB 분류를 기준으로 태그를 묶는다.
운영은 `ddl-auto=validate`를 사용하므로 애플리케이션이 컬럼을 자동 생성한다고 가정하지 않는다.
ALTER TABLE의 메타데이터 잠금과 MySQL DDL의 암묵적 커밋을 고려하여 적용한다.

상세 적용·검증 절차는 [음식 태그 분류 컬럼](../../../../../../docs/database/food-tag-group.md)을 참고한다.

### V14__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V15__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V19__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V20__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V22__manage_food_catalog

로컬 음식 관리 도구에서 생성한 데이터 변경. 음식 ID를 보존한 수정 및 연결 데이터 삭제.
신규 음식은 이 Flyway에서 태그·레시피와 함께 등록. 배치는 DB 음식의 영상만 수집. 삭제 후 행동 이력은 기존 보존 정책 유지.
MySQL 8.4 사전 검증 및 백업 후 배포 필요.

### V23: 접속·접근 감사 처리방침 확인 문서 등록

`V23__register_2026_12_15_privacy_policy.sql`은 12월 15일 시행 예정 처리방침의 URL과 원문
SHA-256을 새 행으로 추가한다. 기존 문서와 회원 결정 이력은 수정하지 않는다. 가입 시 필수
확인은 유지하고 `existing_member_confirmation_version=NULL`로 기존 회원 차단형 재동의는
추가하지 않는다. 선택 동의와 이력 활용 정책 버전도 유지한다.

시행 시각은 한국 12월 15일 0시에 해당하는 `2026-12-14 15:00:00 UTC`다. 시행 직전까지 현재
문서 API는 10월 27일 버전을 반환하고, 경계 시각부터 새 버전을 반환한다. 새 날짜 URL·해시와
개정 공고 게시를 확인한 뒤 등록하며, 시행일에 정적 대표 URL도 새 버전으로 전환해야 한다.
공고가 준비한 날짜에 게시되지 않으면 배포 전에 공고·시행일과 원문·등록 해시를 함께 재검토한다.
