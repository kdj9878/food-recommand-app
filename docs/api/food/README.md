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

음식 이미지의 `imageUrl`은 필수 설정 `FOOD_IMAGES_BASE_URL` 기준 HTTPS 절대 URL이다.
표준 음식 PNG 상대 경로는 항상 `/assets/images/foods/webp-v1/<slug>.webp`로 변환한다.
개발·운영은 공용 CloudFront origin을 사용한다. DB 경로와 응답 필드 구조는 유지한다.
설정이 없거나 비어 있으면 서버 기동에 실패한다. 기존 HTTP(S) 절대 URL은 유지한다.
설정과 전환 방법은 [Backend 정적 이미지](../../../backend/README.md#정적-이미지)를 따른다.
