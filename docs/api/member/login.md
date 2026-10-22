# SSO 로그인

```http
POST /api/auth/sso/{provider}/login
Content-Type: application/json
```

## 요청

```json
{
  "idToken": "google-id-token",
  "deviceId": "device-installation-id",
  "platform": "android"
}
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `idToken` | string | 예 | 공백 불가, 최대 8 KiB, SSO 제공자를 통해 검증 |
| `authorizationCode` | string | Apple만 예 | 최대 2 KiB, Google 요청에는 포함하지 않음 |
| `rawNonce` | string | Apple만 예 | 32~128자, Google 요청에는 포함하지 않음 |
| `deviceId` | string | 예 | 공백 불가, 최대 100자 |
| `platform` | string | 예 | Google은 `android` 또는 `ios`, Apple은 `ios` |

Apple 요청은 `authorizationCode`와 Apple 인증 요청에서 SHA-256으로 해시하기 전의
`rawNonce`를 함께 전달한다. 서버는 ID Token의 nonce claim과 `SHA-256(rawNonce)`를 비교한다.
미가입 여부를 확인하는 첫 로그인 요청은 authorization code를 소비하지 않는다. 등록 회원은
Apple token API에서 code 교환과 교환된 ID Token의 동일 계정 검증까지 성공해야 로그인된다.

계정 식별자는 검증된 `idToken`의 `sub` claim만 사용한다. 이메일과 표시 이름은
요청하거나 서버에 저장하지 않는다.

## 성공 응답

등록된 회원은 `200 OK`와 토큰 쌍을 반환한다.

```json
{
  "registered": true,
  "gender": "F",
  "birthYear": 2000,
  "accessToken": "access-token",
  "refreshToken": "refresh-token",
  "accessTokenExpiresIn": 1800,
  "refreshTokenExpiresIn": 2592000
}
```

`registered=true`이면 앱은 현재 중요 필수 문서 재동의 대상을 조회한다. 대상이 없으면 바로
로그인을 완료하고, 대상이 있으면 재동의 완료 전까지 회원 전용 화면으로 진입하지 않는다.
로그인 안내에서
"로그인하면 메추리 이용약관에 동의하고 개인정보 처리방침을 확인한 것으로 봅니다."를
표시한다. 안내 문구를 누르면 서버의 현재 `SERVICE_TERMS`와 `PRIVACY_PROCESSING`
문서를 각각 열람할 수 있다. 두 유형 중 하나라도 없거나 전문 URL을 실행하지 못하면
빈도로 통과시키지 않고 사용자에게 오류를 안내한다.
재동의를 거부하면 회원 탈퇴로 처리하지 않고 인증 세션을 종료한다.
`registered=false`이면 현재 문서 동의 화면에서 사용자가 직접 선택한 필수 문서 ID만 포함해
회원가입을 요청한다.

미등록 계정도 `200 OK`이며 `registered`는 `false`, 프로필과 토큰은 `null`, 만료 시간은 `0`이다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `idToken` 또는 `deviceId`가 공백·누락됨 | `Validation failed.` |
| `400 Bad Request` | `deviceId`가 100자를 초과함 | `Validation failed.` |
| `400 Bad Request` | `platform`이 `android`, `ios`가 아님 | `Validation failed.` |
| `400 Bad Request` | Apple 필수 credential 누락, Apple의 Android 요청 또는 Google에 Apple 필드 포함 | `Validation failed.` |
| `401 Unauthorized` | 지원하지 않는 SSO 제공자 | `지원하지 않는 SSO 제공자입니다.` |
| `401 Unauthorized` | ID token 검증 실패 | `SSO ID Token이 올바르지 않습니다.` |
| `401 Unauthorized` | Apple authorization code 만료·재사용·교환 거부 | `Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.` |
| `503 Service Unavailable` | Apple 공개키 조회 일시 장애 | `Apple 로그인 서비스에 연결할 수 없습니다.` |
| `503 Service Unavailable` | Apple token API 연결·서버·응답 오류 | `Apple 로그인 서비스에 연결할 수 없습니다.` |
| `500 Internal Server Error` | 토큰 발급 등 처리되지 않은 서버 오류 | `Internal server error.` |

필드 검증 실패의 상세 필드는 공통 오류 응답의 `fields`에 포함된다.

앱은 실패 응답의 `message`, `fields` 또는 응답 본문을 그대로 표시하지 않는다.
인증 API의 4xx는 일반 요청 실패 안내, 5xx는 일시적인 서버 문제 안내로 변환한다.
로그인 실패 안내는 로그인 모달보다 위의 대화상자로 표시하고, 확인 후 재시도를 허용한다.
사용자의 SSO 인증 취소는 오류로 안내하지 않는다. 정상적인 기존 세션 만료는 기존의
세션 만료 처리 흐름을 유지한다.

운영자는 Backend의 Apple 인증 `WARN` 로그에서 `stage`, `reason` 또는 허용된
`appleError`를 확인하고, 같은 `requestId`의 요청 완료 로그에서 HTTP 상태를 확인한다.
검증된 실제 claim이나 credential 값은 로그에 포함하지 않는다. 상세 단계와 사유 코드는
[Backend 로그 가이드](../../../backend/README.md#apple-인증-실패-추적)를 참고한다.
