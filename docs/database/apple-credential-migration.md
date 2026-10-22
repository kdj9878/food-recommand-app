# Apple credential 테이블 마이그레이션

## 목적

Apple authorization code 교환으로 발급된 refresh token을 평문으로 저장하지 않고 회원별
AEAD 암호문으로 보관하기 위한 스키마를 추가한다. 로그인과 회원가입에서 실제 암호화 저장을
수행하며, 회원 탈퇴 시 암호문을 비동기 철회 outbox로 옮겨 Apple API 장애와 분리한다.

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

`V5__create_apple_token_revocation_jobs.sql`은 다음 철회 outbox를 생성한다.

| 컬럼 | 타입 | 계약 |
| --- | --- | --- |
| `id` | `BINARY(16)` | 철회 작업 기본키 |
| `member_id` | `BINARY(16)` | 운영 추적용 내부 회원 UUID, 회원 테이블 FK 없음 |
| `encrypted_refresh_token` | `VARBINARY(2048)` | credential에서 이동한 GCM 암호문 |
| `encryption_iv` | `BINARY(12)` | 복호화에 사용할 96-bit GCM nonce |
| `key_version` | `VARCHAR(50)` | 복호화 키 버전 |
| `status` | `VARCHAR(20)` | 처리 대기 `PENDING` 또는 재시도 소진 `EXHAUSTED` |
| `attempt_count` | `INT` | 완료된 실패 횟수 |
| `next_attempt_at` | `DATETIME(6)` | 다음 실행 시각, 소진 상태에서는 `NULL` |
| `last_attempt_at` | `DATETIME(6)` | 마지막 실행 시각 |
| `created_at`, `updated_at` | `DATETIME(6)` | UTC 기준 생성·변경 시각 |

`(status, next_attempt_at, id)` 인덱스는 실행 가능한 작업의 제한 조회와 안정적인 순서를
지원한다. `member_id` unique key는 한 탈퇴 회원에 철회 작업이 중복 생성되는 것을 막는다.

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

## 암호화 키 교체 절차

예를 들어 `v1`에서 `v2`로 교체할 때 다음 순서를 지킨다. Backend는 활성 키가 키 링에 없거나
키 링의 어느 키라도 Base64 디코딩 결과가 32바이트가 아니면 기동하지 않는다. Batch도 철회
기능이 활성화된 경우 키 링 전체를 기동 시 검증한다.

1. 새로운 32바이트 키를 생성해 secret manager에 `v2`로 등록한다.
2. Batch에 `v1=<이전 키>,v2=<새 키>` 키 링을 먼저 배포하고 정상 기동을 확인한다.
3. Backend에도 같은 키 링을 배포하되 활성 버전은 아직 `v1`으로 유지한다.
4. 두 서버가 기존 `v1` credential을 계속 처리하는지 확인한다.
5. Backend의 `APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION`을 `v2`로 변경하고 서버를
   재기동한다.
6. Apple 재로그인 후 해당 credential의 `key_version`이 `v2`이고 `updated_at`이 증가했는지
   확인한다.
7. Batch에도 활성 버전 `v2`를 설정하고 `APPLE_CREDENTIAL_REENCRYPTION_ENABLED=true`로
   변경한 뒤 재기동한다. 재암호화 Job이 기존 credential을 제한된 개수씩 처리한다.
8. `member_apple_credentials`의 `v1` 행이 0건이면 재암호화 Job을 다시 비활성화하고 Batch를
   재기동한다.
9. 두 테이블에서 `v1` 행이 모두 사라지고 철회 backlog도 비어 있는지 확인한 뒤에만 두 서버의
   키 링에서 `v1`을 제거한다.

키 버전별 잔존 자료는 원문이나 암호문을 출력하지 않고 다음 쿼리로 확인한다.

```sql
SELECT 'credential' AS source, key_version, COUNT(*) AS row_count
FROM member_apple_credentials
GROUP BY key_version
UNION ALL
SELECT 'revocation_job' AS source, key_version, COUNT(*) AS row_count
FROM apple_token_revocation_jobs
GROUP BY key_version
ORDER BY source, key_version;
```

재암호화 Job은 `member_apple_credentials`만 처리한다. 탈퇴 과정에서 outbox로 이동한 암호문은
Apple token 철회 Job이 처리할 때까지 기존 키가 필요하다. 따라서 credential 재암호화가 끝나도
`apple_token_revocation_jobs`에 `v1` 행이 한 건이라도 남아 있으면 Backend와 Batch에서 `v1`
키를 계속 유지한다. 키 값이나 암호문 지문은 점검 로그와 작업 문서에 남기지 않는다.

## 배포 순서

1. Backend 배포 과정에서 Flyway V4, V5와 V7을 적용한다.
2. credential 테이블, FK와 철회 outbox 인덱스가 생성됐는지 확인한다.
3. 암호화 키 링을 주입한 Backend를 배포해 탈퇴 outbox 생성을 활성화한다.
4. 동일한 복호화 키 링과 Apple 자격 증명, 철회 재시도 설정을 주입한 Batch를 배포한다.
5. Batch의 `exhausted` 철회 지표에 운영 경보를 연결한다.
6. Apple Developer Program 팀의 App ID capability와 provisioning profile을 준비한 뒤 개발
   실기기에서 가입·재로그인·탈퇴를 검증하고, 운영 TestFlight에서 같은 시나리오를 재검증한다.

확인 쿼리:

```sql
SHOW CREATE TABLE member_apple_credentials;
SHOW CREATE TABLE apple_token_revocation_jobs;

SELECT
    column_name,
    column_type,
    is_nullable,
    column_key
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name IN ('member_apple_credentials', 'apple_token_revocation_jobs')
ORDER BY ordinal_position;
```

## 롤백

이 migration을 적용한 애플리케이션을 이전 버전으로 되돌리는 것만으로 기존 기능에는 영향이
없다. 테이블 삭제가 필요한 경우 저장·철회 애플리케이션이 실행되지 않는지와 철회되지 않은 Apple
refresh token이 없는지 먼저 확인한 뒤 수동으로 수행한다. 철회 outbox를 credential 테이블보다
먼저 확인하며, 남은 작업을 삭제하면 Apple 계정 연결 해제가 유실될 수 있다.

```sql
DROP TABLE apple_token_revocation_jobs;
DROP TABLE member_apple_credentials;
```

운영 환경의 down migration은 자동 실행하지 않는다.
