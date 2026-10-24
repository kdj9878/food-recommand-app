# 좋아요 API

모든 요청에 Bearer 액세스 토큰이 필요하다.

목록의 `imageUrl`은 음식 API와 같은 규칙을 사용한다. 필수 설정 `FOOD_IMAGES_BASE_URL`에
상대 경로를 결합해 HTTPS 절대 URL로 반환한다. 미설정·빈 값이면 서버 기동에 실패한다.
기존 HTTP(S) 절대 URL은 그대로 유지한다. [설정 방법](../../../backend/README.md#정적-이미지).
표준 음식 경로는 항상 `/assets/images/foods/webp-v1/<slug>.webp`로 반환한다.

| Method | Path | 문서 |
| --- | --- | --- |
| `GET` | `/api/me/liked-foods` | [좋아요 목록 조회](get-liked-foods.md) |
| `POST` | `/api/me/liked-foods/{foodId}` | [좋아요 추가](add-liked-food.md) |
| `DELETE` | `/api/me/liked-foods/{foodId}` | [좋아요 삭제](remove-liked-food.md) |
