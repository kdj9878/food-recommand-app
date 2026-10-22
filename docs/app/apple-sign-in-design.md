# Apple 로그인 구현 설계

## 상태와 목적

이 문서는 App Store 심사 지침 4.8 대응을 위한 확정 설계다. Backend에는 provider별 요청 검증,
Apple ID Token 검증, authorization code 교환, refresh token 암호화 저장과 탈퇴 시 비동기
token 철회, Flutter iOS 인증 연동이 구현되어 있다. 실제 Apple 개발 계정과 운영 TestFlight
검증은 별도 운영 단계로 남아 있다.

## 확정 범위와 계정 정책

- iOS 로그인 화면에 Google 로그인과 Apple 로그인을 동등한 선택지로 제공한다.
- Android는 Google 로그인만 제공한다.
- 회원은 `sso_provider + sso_external_id`로 식별하며 Apple의 검증된 `sub`를 외부 ID로 사용한다.
- 이메일이 같아도 Google 회원과 Apple 회원을 자동으로 병합하지 않는다.
- 계정 연결 기능은 이번 범위에 포함하지 않는다.
- Apple의 이메일 가리기를 허용하고 이메일과 이름을 가입 필수 정보로 사용하지 않는다.
- Apple이 이름을 다시 제공하지 않는 경우에도 로그인과 가입이 가능해야 한다.
- 로그인 제공자와 관계없이 기본 기능과 필수 문서 확인 절차를 동일하게 적용한다. 제공자 전용
  선택 동의인 `GOOGLE_PROFILE`은 Google 회원에게만 표시하고 Apple 회원에게는 적용하지 않는다.
- 로그아웃은 앱과 서버 세션만 종료하며 Apple 계정 연결을 해제하지 않는다.
- Apple 회원 탈퇴 시 서비스 데이터 삭제와 Apple refresh token 철회를 함께 요청한다.
- Apple 회원은 이번 범위에서 Android 로그인을 지원하지 않는다.

## Apple Developer 설정

### 앱 식별자

| 환경 | Bundle ID | 설정 |
| --- | --- | --- |
| 운영 | `xyz.meochuri.app` | Sign in with Apple을 primary App ID로 활성화 |
| 개발 | `xyz.meochuri.app.dev` | 운영과 분리된 primary App ID로 활성화 |

개발 계정과 운영 계정의 Apple `sub`와 토큰을 섞지 않도록 두 App ID를 그룹으로 묶지 않는다.
향후 웹이나 Android Apple 로그인을 지원할 때만 Services ID, 도메인과 HTTPS return URL을
추가한다. 현재 네이티브 iOS 범위에는 Services ID와 redirect URI가 필요하지 않다.

각 App ID의 capability 변경 뒤 provisioning profile을 다시 생성하거나 Xcode 자동 서명이
갱신하도록 한다. Runner target에는 `Sign in with Apple` capability를 추가하고 entitlement의
`com.apple.developer.applesignin` 값을 `Default`로 설정한다.

Sign in with Apple capability를 포함한 실기기 서명은 Apple Developer Program 팀이 필요하다.
Personal Team은 해당 capability의 provisioning profile을 만들 수 없으므로 Debug와 Release 모두
실기기 검증이 불가능하며, 유료 팀 등록과 App ID 설정을 마친 뒤 검증한다.

### 서버 키

개발·운영 App ID별로 Sign in with Apple private key를 생성하고 다음 값을 각 환경의 secret
manager 또는 배포 환경변수로 주입한다.

| 설정 | 의미 | 보관 정책 |
| --- | --- | --- |
| `APPLE_CLIENT_ID` | 해당 환경의 Bundle ID | 일반 설정 |
| `APPLE_TEAM_ID` | Apple Developer Team ID | 일반 설정 |
| `APPLE_KEY_ID` | Sign in with Apple private key ID | 일반 설정 |
| `APPLE_PRIVATE_KEY` | `.p8` private key 내용 | secret, 저장소와 로그에 기록 금지 |
| `APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION` | 새 credential에 사용할 AES 키 버전 | 일반 설정 |
| `APPLE_CREDENTIAL_ENCRYPTION_KEYS` | `version=base64Key` 형식의 AES-256 키 링 | secret, DB·저장소와 로그에 기록 금지 |

서버는 위 값으로 ES256 client secret을 생성한다. client secret은 장기 고정 문자열로 저장하지
않고 짧은 유효기간으로 생성하거나 안전하게 캐시한다. 키 교체 시 새 키 배포와 검증을 마친 뒤
기존 키를 폐기한다.

credential 키 링에는 복호화가 필요한 모든 버전을 유지한다. 새 키는 활성 버전으로 지정하고
기존 credential 재암호화를 마친 뒤 이전 버전을 제거한다.

## iOS 인증 요청

1. 앱이 암호학적으로 안전한 임의의 `rawNonce`를 매 인증 시도마다 생성한다.
2. 앱은 `SHA-256(rawNonce)`를 Apple 인증 요청의 nonce로 전달한다.
3. Apple credential에서 `identityToken`과 `authorizationCode`를 읽는다.
4. 앱은 원문 `rawNonce`, ID Token과 authorization code를 현재 로그인 또는 가입 요청에 담는다.
5. 앱은 이메일과 이름을 서버로 전송하지 않는다.

`rawNonce`, ID Token과 authorization code는 인증 흐름의 메모리에만 두며 로그, 분석 이벤트와
로컬 저장소에 기록하지 않는다. authorization code는 일회용이며 Apple 문서상 5분 동안만
유효하므로 가입 화면에서 만료되면 Apple 인증을 다시 실행한 뒤 가입 요청을 재시도한다.

## 인증 API 계약

기존 경로를 유지하고 `provider=apple`을 추가한다.

```http
POST /api/auth/sso/apple/login
Content-Type: application/json
```

```json
{
  "idToken": "apple-identity-token",
  "authorizationCode": "apple-authorization-code",
  "rawNonce": "client-generated-raw-nonce",
  "deviceId": "device-installation-id",
  "platform": "ios"
}
```

```http
POST /api/auth/sso/apple/signup
Content-Type: application/json
```

```json
{
  "idToken": "apple-identity-token",
  "authorizationCode": "apple-authorization-code",
  "rawNonce": "client-generated-raw-nonce",
  "deviceId": "device-installation-id",
  "platform": "ios",
  "requiredConsentDocumentIds": [
    "11111111-1111-1111-1111-111111111111"
  ]
}
```

provider별 필드 제약은 다음과 같다.

| provider | `idToken` | `authorizationCode` | `rawNonce` | `platform` |
| --- | --- | --- | --- | --- |
| `google` | 필수, 최대 8 KiB | 허용하지 않음 | 허용하지 않음 | `android`, `ios` |
| `apple` | 필수, 최대 8 KiB | 필수, 최대 2 KiB | 필수, 32~128자 | `ios`만 허용 |

알 수 없는 필드가 조용히 무시되지 않도록 요청 DTO의 provider별 검증에서 위 계약을 강제한다.
Apple 로그인 성공 응답, 미가입 응답과 회원가입 성공 응답은 기존 Google API 형식을 유지한다.
Apple 가입에는 `GOOGLE_PROFILE` 선택 동의를 적용하거나 People API를 호출하지 않는다.

### 서버 검증 순서

Apple 요청은 다음 순서로 처리한다.

1. provider와 platform 조합, 필수 필드와 최대 길이를 검증한다.
2. Apple JWK 집합에서 JWT header의 `kid`에 맞는 키를 선택해 ID Token의 RS256 서명을 검증한다.
3. `iss=https://appleid.apple.com`, `aud=APPLE_CLIENT_ID`, 만료 시각과 `sub` 존재 여부를 검증한다.
4. ID Token의 `nonce`가 `SHA-256(rawNonce)`와 일치하는지 검증한다.
5. 회원 조회와 생성에는 검증된 `sub`만 사용한다.
6. 등록 회원 로그인과 신규 회원가입 시 authorization code를 Apple `/auth/token`에서 교환한다.
7. 교환 응답의 ID Token도 같은 기준으로 검증하고 최초 ID Token과 `sub`가 같은지 확인한다.
8. 발급받은 refresh token을 암호화해 회원별 Apple credential로 저장하거나 갱신한다.

미가입 여부를 확인하는 첫 로그인 요청에서는 ID Token만 검증하고 authorization code를 소비하지
않는다. 이어지는 가입 요청에서 code를 교환한다. 등록 회원 로그인에서는 code 교환까지 성공해야
자체 Access Token과 Refresh Token을 발급한다. Apple JWK는 `Cache-Control` 범위에서 캐시하되
알 수 없는 `kid`가 들어오면 한 번 새로 조회한 뒤 실패 처리한다.

### 오류 계약

기존 `ApiErrorResponse` 구조를 유지한다.

| 상태 | 발생 조건 | 메시지 |
| --- | --- | --- |
| `400 Bad Request` | provider별 필드 누락·금지 필드·길이·platform 위반 | `Validation failed.` |
| `401 Unauthorized` | 지원하지 않는 provider | `지원하지 않는 SSO 제공자입니다.` |
| `401 Unauthorized` | Apple 서명, issuer, audience, 만료, nonce 또는 `sub` 검증 실패 | `SSO ID Token이 올바르지 않습니다.` |
| `401 Unauthorized` | authorization code 만료·재사용·교환 실패 | `Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.` |
| `503 Service Unavailable` | Apple 공개키 또는 token API의 일시 장애 | `Apple 로그인 서비스에 연결할 수 없습니다.` |

서버는 Apple 응답 본문, ID Token, authorization code, nonce, refresh token과 client secret을
오류 메시지나 로그에 포함하지 않는다.

## Apple refresh token 저장과 탈퇴

Apple refresh token은 `member_profiles`에 직접 추가하지 않고 회원 ID를 키로 하는 별도 credential
테이블에 애플리케이션 수준 AEAD 암호문으로 저장한다. 암호화 키는 DB와 분리된 secret manager에
보관한다. ID Token, authorization code와 Apple access token은 저장하지 않는다.

기존 `DELETE /api/me` 요청과 응답은 변경하지 않는다. Apple 회원 탈퇴 트랜잭션은 암호화된
refresh token을 회원 credential에서 제거하고, 같은 토큰을 담은 철회 작업을 생성한 뒤 서비스
회원 탈퇴를 완료한다. 철회 작업은 Apple `/auth/revoke`에 `token_type_hint=refresh_token`으로
요청하며 성공할 때까지 제한된 backoff로 재시도한다. 작업 레코드에는 외부 ID나 이메일을 넣지
않고 성공 시 token 암호문을 즉시 삭제한다. 일정 횟수 이상 실패하면 운영 경보를 발생시키되
작업을 삭제하지 않는다. 기본 정책은 1분부터 최대 6시간까지 지수 backoff를 적용해 10회
시도하며, `recommend_food_apple_token_revocation_total{result="exhausted"}` 증가를 운영
경보 대상으로 삼는다.

Backend는 탈퇴 트랜잭션과 outbox 생성만 담당한다. Batch의 전용 Scheduler가
`appleTokenRevocationJob`을 실행하고, Job은 작업별 독립 트랜잭션과 행 잠금으로 Apple API 호출,
재시도 예약과 성공 작업 삭제를 수행한다. Backend 애플리케이션에서는 스케줄링을 활성화하지 않는다.

Apple API 장애 때문에 사용자의 서비스 회원 탈퇴를 막지 않는다. 자체 회원 탈퇴와 철회 작업
생성을 하나의 DB 트랜잭션으로 묶어 토큰 철회 요청이 유실되지 않게 한다.

## 구현 단위

1. [진행 중] 운영 env 예제와 배포 전 검증기에 Apple private key와 credential 암호화 키 설정을
   반영했다. 실제 운영 secret 주입, 유료 팀 설정과 실기기 provisioning은 대기 중이다.
2. [완료] Backend에 provider별 요청 검증, Apple ID Token 검증과 authorization code 교환을 추가한다.
3. [완료] Apple credential 암호화 저장과 비동기 철회 작업을 위한 Flyway migration을 추가한다.
4. [완료] Backend 탈퇴 흐름에 철회 작업 생성을, Batch Job에 철회와 재시도를 연결한다.
5. [완료] Flutter에 Apple authenticator, nonce 생성과 공식 스타일 로그인 버튼을 추가한다.
6. [진행 중] API와 저장소 내부 운영 문서, 새 대외 이용약관·개인정보 처리방침 버전과 App Privacy
   신고 후보를 실제 구현에 맞게 갱신했다. 배포 서명된 archive의 통합 Privacy Report와 App Store
   Connect 최종 신고는 출시 전에 확정한다.
7. 개발 계정, 이메일 가리기 계정과 운영 TestFlight에서 가입·재로그인·탈퇴를 검증한다.

### 출시 전 문서 전환

현재 게시된 `2026-09-01` 이용약관과 개인정보 처리방침 원문은 Google 로그인만 반영한 버전이며
게시 이력 보존을 위해 덮어쓰지 않는다. Apple 로그인을 운영 배포하기 전에 다음 절차를 완료한다.

1. [완료] Apple 계정 식별자, 암호화 refresh token, 외부 인증 처리와 국외 처리 내용을 반영한
   `2026-11-21` 시행 약관과 개인정보 처리방침 버전을 작성한다.
2. [완료] 새 시행일 URL과 content hash를 등록하는 Flyway migration을 작성한다.
3. 기존 회원의 중요 필수 문서 재확인 흐름과 신규 회원 가입 문서가 새 버전을 표시하는지 확인한다.
4. [진행 중] `docs/privacy/store-data-disclosure.md`의 App Privacy 후보에 Apple 로그인 데이터
   흐름을 반영했다. 실제 제출 archive의 통합 Privacy Report와 대조한 뒤 App Store Connect
   신고를 갱신한다.

## 이번 범위 밖 후속 항목

- Android와 웹의 Apple 로그인
- Google 계정과 Apple 계정의 연결 또는 병합
- Services ID와 웹 callback endpoint
- Apple server-to-server 계정 변경 알림 endpoint

## Apple 공식 참고 자료

- [Sign in with Apple App ID 활성화](https://developer.apple.com/help/account/identifiers/enable-app-capabilities)
- [Sign in with Apple private key 생성](https://developer.apple.com/help/account/capabilities/create-a-sign-in-with-apple-private-key)
- [Authorization code와 refresh token 검증](https://developer.apple.com/documentation/signinwithapplerestapi/generate-and-validate-tokens)
- [Apple token 철회](https://developer.apple.com/documentation/signinwithapplerestapi/revoke-tokens)
- [회원 탈퇴와 token 철회 처리](https://developer.apple.com/documentation/technotes/tn3194-handling-account-deletions-and-revoking-tokens-for-sign-in-with-apple)
