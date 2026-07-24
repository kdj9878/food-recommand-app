# 좋아요 추가

```http
POST /api/me/liked-foods/{foodId}
Authorization: Bearer {accessToken}
```

| 이름 | 위치 | 타입 | 설명 |
| --- | --- | --- | --- |
| `foodId` | path | integer | 좋아요에 추가할 음식 식별자 |

## 성공 응답

`204 No Content`

이미 좋아요한 음식이면 새로운 행을 만들지 않고 동일하게 `204 No Content`를 반환한다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 |
| `500 Internal Server Error` | 좋아요 저장 중 처리되지 않은 오류 |

현재 서비스는 음식 존재 여부를 먼저 검증하지 않는다. 존재하지 않는 음식 ID 처리 결과는 DB 제약 구성에 따라 달라질 수 있으므로 클라이언트가 의존할 실패 계약으로 정의하지 않는다.
