# 기존 회원 약관 확인 구분 마이그레이션

## 목적

약관·개인정보 문서의 모든 개정본은 버전별로 보존하되, 기존 회원의 서비스 진입 전 확인은
권리·의무에 중요한 변경으로 분류된 필수 문서에만 적용한다. 신규 회원은 중요도와 관계없이 가입
시점의 모든 현재 필수 문서를 확인한다.

## 스키마 변경

운영 애플리케이션 배포 전에 다음 SQL을 적용한다.

```sql
ALTER TABLE consent_documents
    ADD COLUMN existing_member_confirmation_version VARCHAR(50) NULL
    AFTER required;

UPDATE consent_documents
SET existing_member_confirmation_version = document_version
WHERE required = TRUE;
```

기존 필수 문서는 보수적으로 각 문서 버전을 새로운 확인 기준으로 설정한다. 선택 문서는 기존
회원의 서비스 진입을 제한하는 문서가 아니므로 확인 정책 버전을 `NULL`로 유지한다.

## 신규 문서 등록 기준

새 문서 행을 등록할 때 값을 명시한다.

- `required = FALSE`: `existing_member_confirmation_version = NULL`
- `required = TRUE`, 중요한 변경: 새 문서의 `document_version`
- `required = TRUE`, 안내만 필요한 변경: 직전 중요한 변경의
  `existing_member_confirmation_version` 승계

중요한 변경에는 가입 자격, 회원의 주요 의무, 이용 제한·탈퇴 조건, 유료 조건, 책임 범위 및 필수
개인정보 처리 조건의 변경을 포함한다. 오탈자, 문장 정리, 조항 번호와 권리·의무에 영향을 주지
않는 설명 보완은 안내만 필요한 변경으로 분류한다. 예를 들어 `terms-v2`가 중요한 변경이고
`terms-v3`가 안내용 개정이면 두 행 모두 확인 정책 버전 `terms-v2`를 사용한다. 따라서 `v2`를
확인한 회원은 다시 확인하지 않고, `v2`를 놓친 회원은 `v3` 전문을 확인한다.

## 검증

```sql
SELECT
    consent_type,
    document_version,
    required,
    existing_member_confirmation_version,
    effective_at
FROM consent_documents
ORDER BY consent_type, effective_at, id;
```

다음 조건을 확인한다.

1. 선택 문서의 확인 정책 버전이 `NULL`임
2. 중요한 필수 개정본은 기존 회원의 필수 확인 API에 표시됨
3. 안내용 필수 개정본은 기존 회원의 필수 확인 API에 표시되지 않음
4. 신규 가입에는 안내용 개정본을 포함한 현재 필수 문서 전체가 요구됨

## 롤백

애플리케이션을 이전 버전으로 되돌린 뒤 다음 SQL을 적용한다.

```sql
ALTER TABLE consent_documents
    DROP COLUMN existing_member_confirmation_version;
```

컬럼 제거 전 중요한 변경 분류 기록이 사라져도 되는지 확인한다.

## 2026-11-21 오류·진단 선택 동의 추가 등록

`V8__register_2026_11_21_crash_diagnostics_consent.sql`은 스키마 변경 없이 새 문서 행을 추가한다.
기존 필수 재확인 흐름은 변경하지 않으며, 오류·진단 동의는 선택 항목으로 유지한다.
새 문서 시행 시 기존 버전에 대한 동의는 승계되지 않는다. 새 원문을 확인하고 동의하기 전까지
해당 항목은 현재 문서 기준 미동의 상태이므로 진단 보고서 전송이 제한될 수 있다.
기존 문서와 회원 결정 이력은 삭제하거나 덮어쓰지 않는다.

새 버전 URL과 SHA-256을 먼저 게시·검증하고 V8을 적용한다. 시행 시각은
`2026-11-21 00:00:00 Asia/Seoul` = `2026-11-20T15:00:00Z`이며 시행 전 대표 URL은
기존 버전을 유지한다. 시행일에 정적 사이트의 대표 URL을 전환한다. 관련 원문은
[새 오류·진단 동의서](../privacy/versions/crash-diagnostics-consent-2026-11-21.md) 참고.

## 2026-10-27 예정 문서 데이터 보정 (V9)

운영 DB 읽기 점검에서 V1~V8 성공, 기존 문서 URL·해시 9건 일치, 11월 예정본 3건의
회원 결정 이력 0건을 확인했다. 9월 문서에는 결정 이력이 있어 그대로 보존한다.
이 확인은 V9의 실제 실행을 뜻하지 않는다.

`V9__reschedule_unaccepted_legal_documents_to_2026_10_27.sql`은 예정본의 문서 ID를 유지하고
버전·UTC 시행일·URL·SHA-256을 10월 개정본과 일치시킨다. 이용약관의 기존 회원 확인 버전도
`2026-10-27`로 변경하며, 나머지 두 문서의 확인 버전은 NULL을 유지한다.
Java·API·영구 스키마는 변경하지 않는다. V6/V8 파일과 과거 날짜 원문도 유지한다.

SQL은 실행 직전에 대상 3건·예상 해시·참조 이력 0건·대체 버전 부재를 검사하고,
어긋나면 임시 테이블 CHECK 제약으로 UPDATE 전에 실패한다.
새 문서 URL을 먼저 게시하고 해시 확인 후 Backend의 V9를 적용한다.
이후 대표 URL과 동의 API가 `2026-10-27`, `2026-10-26T15:00:00Z` 및 새 해시를 반환하는지 확인한다.
기존 9월 동의가 새 Crashlytics 문서로 승계되지는 않으며 새 선택 동의 전에는 미동의 상태다.
V9 적용 뒤 새 문서 동의가 발생하면 기존 행을 다시 수정해 롤백하지 않는다.
