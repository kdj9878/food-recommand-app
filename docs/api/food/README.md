# 음식 API

기본 경로는 `/api/foods`이며 현재 모든 음식 API는 인증 없이 호출할 수 있다.

| Method | Path | 문서 |
| --- | --- | --- |
| `GET` | `/api/foods/recommendation-options` | [추천 필터 옵션 조회](get-recommendation-options.md) |
| `GET` | `/api/foods/search-options` | [검색 필터 옵션 조회](get-search-options.md) |
| `GET` | `/api/foods/recommendations` | [음식 추천 목록 조회](get-recommendations.md) |
| `GET` | `/api/foods/search` | [음식 검색](search-foods.md) |
| `GET` | `/api/foods/{foodId}` | [음식 상세 조회](get-food.md) |
| `GET` | `/api/foods/{foodId}/mukbang-videos` | [먹방 영상 조회](get-mukbang-videos.md) |

추천과 검색 목록의 음식 ID는 현재 JSON 문자열이며, 상세 응답의 음식 ID는 숫자다.
