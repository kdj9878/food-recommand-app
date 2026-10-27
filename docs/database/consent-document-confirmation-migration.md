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
