# SSO 로그인

```http
POST /api/auth/sso/google/login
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
| `idToken` | string | 예 | 공백 불가, SSO 제공자를 통해 검증 |
| `deviceId` | string | 예 | 공백 불가, 최대 100자 |
| `platform` | string | 예 | `android` 또는 `ios` |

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
| `401 Unauthorized` | 지원하지 않는 SSO 제공자 | `지원하지 않는 SSO 제공자입니다.` |
| `401 Unauthorized` | ID token 검증 실패 | `SSO ID Token이 올바르지 않습니다.` |
| `500 Internal Server Error` | 토큰 발급 등 처리되지 않은 서버 오류 | `Internal server error.` |

필드 검증 실패의 상세 필드는 공통 오류 응답의 `fields`에 포함된다.
