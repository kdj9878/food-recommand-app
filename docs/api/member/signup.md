# SSO 회원 가입

```http
POST /api/auth/sso/google/signup
Content-Type: application/json
```

## 요청

```json
{
  "externalId": null,
  "email": null,
  "displayName": null,
  "idToken": "google-id-token",
  "name": "사용자",
  "gender": "F",
  "birthYear": 2000,
  "deviceId": "device-installation-id",
  "platform": "ios"
}
```

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 필수 필드 누락 또는 필드 길이·패턴 위반 | `Validation failed.` |
| `401 Unauthorized` | 지원하지 않는 SSO 제공자 | `지원하지 않는 SSO 제공자입니다.` |
| `401 Unauthorized` | ID token 검증 실패 | `SSO ID Token이 올바르지 않습니다.` |
| `500 Internal Server Error` | 이미 가입된 활성 회원 또는 처리되지 않은 가입 오류 | `Internal server error.` |

현재 중복 가입은 `IllegalStateException`으로 처리되어 구체적인 원인이 응답에 노출되지 않는다.

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `externalId` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `email` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `displayName` | string | 아니요 | 신뢰하지 않는 레거시 입력값 |
| `idToken` | string | 예 | 공백 불가 |
| `name` | string | 예 | 공백 불가, 최대 10자 |
| `gender` | string 또는 null | 아니요 | 값이 있으면 `M` 또는 `F` |
| `birthYear` | integer 또는 null | 아니요 | Controller 범위 제약 없음 |
| `deviceId` | string | 예 | 공백 불가, 최대 100자 |
| `platform` | string | 예 | `android` 또는 `ios` |

## 성공 응답

`200 OK`

```json
{
  "name": "사용자",
  "gender": "F",
  "birthYear": 2000,
  "accessToken": "access-token",
  "refreshToken": "refresh-token",
  "accessTokenExpiresIn": 1800,
  "refreshTokenExpiresIn": 2592000
}
```
