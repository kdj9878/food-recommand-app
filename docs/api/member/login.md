# SSO 로그인

```http
POST /api/auth/sso/google/login
Content-Type: application/json
```

## 요청

```json
{
  "externalId": null,
  "email": null,
  "displayName": null,
  "idToken": "google-id-token",
  "deviceId": "device-installation-id",
  "platform": "android"
}
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `externalId` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `email` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `displayName` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `idToken` | string | 예 | 공백 불가, SSO 제공자를 통해 검증 |
| `deviceId` | string | 예 | 공백 불가, 최대 100자 |
| `platform` | string | 예 | `android` 또는 `ios` |

계정 정보는 레거시 입력값이 아니라 검증된 `idToken`에서 가져온다.

## 성공 응답

등록된 회원은 `200 OK`와 토큰 쌍을 반환한다.

```json
{
  "registered": true,
  "name": "사용자",
  "gender": "F",
  "birthYear": 2000,
  "accessToken": "access-token",
  "refreshToken": "refresh-token",
  "accessTokenExpiresIn": 1800,
  "refreshTokenExpiresIn": 2592000
}
```

`registered=true`이면 앱은
[필수 개인정보 동의 대상 조회](get-required-consents.md) 결과가 있을 때만 동의 화면을
표시한다. 대상이 없으면 기존 회원에게 가입용 전체 동의 화면을 반복 표시하지 않는다.
`registered=false`이면 Google 표시 이름으로 가입을 처리한 뒤 선택 항목 동의 화면으로 이동한다.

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
