# 로그아웃

```http
POST /api/auth/sso/logout
Content-Type: application/json
```

## 요청

```json
{"refreshToken": "refresh-token"}
```

`refreshToken`은 필수이며 공백일 수 없다.

## 성공 응답

리프레시 토큰을 폐기하고 `204 No Content`를 반환한다.

존재하지 않거나 이미 폐기된 토큰도 멱등하게 `204 No Content`를 반환한다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | `refreshToken`이 공백 또는 누락됨 |
| `500 Internal Server Error` | 토큰 처리 중 발생한 처리되지 않은 오류 |
