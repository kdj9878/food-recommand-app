# 좋아요 API

모든 요청에 Bearer 액세스 토큰이 필요하다.

| Method | Path | 문서 |
| --- | --- | --- |
| `GET` | `/api/me/liked-foods` | [좋아요 목록 조회](get-liked-foods.md) |
| `POST` | `/api/me/liked-foods/{foodId}` | [좋아요 추가](add-liked-food.md) |
| `DELETE` | `/api/me/liked-foods/{foodId}` | [좋아요 삭제](remove-liked-food.md) |
