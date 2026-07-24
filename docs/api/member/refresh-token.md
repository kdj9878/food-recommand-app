# 토큰 갱신

```http
POST /api/auth/sso/token/refresh
Content-Type: application/json
```

## 요청

```json
{"refreshToken": "refresh-token"}
```

`refreshToken`은 필수이며 공백일 수 없다. 성공하면 기존 리프레시 토큰을 회전한다.

## 성공 응답

`200 OK`

```json
{
  "accessToken": "new-access-token",
  "refreshToken": "new-refresh-token",
  "accessTokenExpiresIn": 1800,
  "refreshTokenExpiresIn": 2592000
}
```

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `refreshToken`이 공백 또는 누락됨 | `Validation failed.` |
| `401 Unauthorized` | 저장된 토큰과 일치하지 않음 | `Refresh token이 올바르지 않습니다.` |
| `401 Unauthorized` | 토큰이 만료 또는 폐기됨 | `Refresh token이 만료되었거나 폐기되었습니다.` |
| `401 Unauthorized` | 이미 회전된 토큰을 다시 사용함 | `Refresh token 재사용이 감지되어 해당 기기의 세션을 폐기했습니다.` |
| `500 Internal Server Error` | 해시·토큰 발급 등 처리되지 않은 오류 | `Internal server error.` |

재사용이 감지되면 같은 토큰 계보의 세션을 폐기한다.
