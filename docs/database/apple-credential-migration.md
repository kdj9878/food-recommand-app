# Apple credential 테이블 마이그레이션

## 목적

Apple authorization code 교환으로 발급된 refresh token을 평문으로 저장하지 않고 회원별
AEAD 암호문으로 보관하기 위한 스키마를 추가한다. 로그인과 회원가입에서 실제 암호화 저장을
수행하며, 회원 탈퇴 시 철회 작업 연결은 후속 애플리케이션 변경에서 수행한다.

## 스키마

`V4__create_member_apple_credentials.sql`이 다음 테이블을 생성한다.

| 컬럼 | 타입 | 계약 |
| --- | --- | --- |
| `member_id` | `BINARY(16)` | `member_profiles.id`를 참조하는 기본키, 회원별 한 행 |
| `encrypted_refresh_token` | `VARBINARY(2048)` | GCM authentication tag를 포함한 refresh token 암호문 |
| `encryption_iv` | `BINARY(12)` | 암호화할 때마다 새로 생성하는 96-bit GCM nonce |
| `key_version` | `VARCHAR(50)` | 복호화 키 선택과 향후 키 교체에 사용할 버전 |
| `created_at` | `DATETIME(6)` | UTC 기준 최초 저장 시각 |
| `updated_at` | `DATETIME(6)` | UTC 기준 마지막 교체 시각 |

`member_id` 기본키가 회원 credential 단건 조회와 갱신을 지원하므로 별도 인덱스를 추가하지
않는다. FK의 `ON DELETE CASCADE`는 탈퇴 직후 credential을 제거하는 애플리케이션 흐름을
대체하지 않는다. tombstone 보존기간이 지난 회원을 물리 삭제할 때 예외적으로 남은 credential이
참조 무결성 때문에 삭제를 막지 않도록 하는 최종 정리 규칙이다.

## 애플리케이션 암호화 설정

Backend는 `AES/GCM/NoPadding`과 256-bit 키를 사용하며, 암호화할 때마다 96-bit nonce를 새로
생성한다. 회원 ID와 키 버전을 additional authenticated data로 인증하므로 암호문을 다른 회원
행으로 옮기거나 키 버전을 변경하면 복호화에 실패한다. 128-bit authentication tag는
`encrypted_refresh_token` 끝에 포함된다.

```dotenv
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
```

키 링은 쉼표로 구분한 `version=base64Key` 목록이다. 새 키를 배포할 때는 이전 키도 함께 두고
활성 버전을 변경한다. 기존 credential을 새 활성 키로 다시 암호화한 사실을 확인한 뒤에만 이전
키를 제거한다. 실제 키는 DB, 저장소와 로그에 기록하지 않고 secret manager에서 주입한다.

## 배포 순서

1. Backend 배포 과정에서 Flyway V4를 적용한다.
2. 테이블과 FK가 생성됐는지 확인한다.
3. Apple credential 암호화 저장 애플리케이션을 배포한다.
4. 탈퇴 철회 처리가 완료되기 전에는 앱의 Apple 로그인 UI를 노출하지 않는다.

확인 쿼리:

```sql
SHOW CREATE TABLE member_apple_credentials;

SELECT
    column_name,
    column_type,
    is_nullable,
    column_key
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'member_apple_credentials'
ORDER BY ordinal_position;
```

## 롤백

이 migration을 적용한 애플리케이션을 이전 버전으로 되돌리는 것만으로 기존 기능에는 영향이
없다. 테이블 삭제가 필요한 경우 저장 애플리케이션이 실행되지 않는지와 철회되지 않은 Apple
refresh token이 없는지 먼저 확인한 뒤 수동으로 수행한다.

```sql
DROP TABLE member_apple_credentials;
```

운영 환경의 down migration은 자동 실행하지 않는다.
