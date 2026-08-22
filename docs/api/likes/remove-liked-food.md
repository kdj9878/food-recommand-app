# 좋아요 삭제

```http
DELETE /api/me/liked-foods/{foodId}
Authorization: Bearer {accessToken}
```

| 이름 | 위치 | 타입 | 설명 |
| --- | --- | --- | --- |
| `foodId` | path | integer | 좋아요에서 제거할 음식 식별자 |

## 성공 응답

`204 No Content`

대상 좋아요가 없어도 삭제 작업은 멱등하게 완료된다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 |
| `500 Internal Server Error` | 좋아요 삭제 중 처리되지 않은 오류 |
