# 검색 이력 API

| Method | Path | 문서 |
| --- | --- | --- |
| `POST` | `/api/me/food-searches` | [확정 검색 저장](create-food-search.md) |
| `POST` | `/api/me/food-searches/{searchSessionId}/selections` | [음식 선택 이벤트 저장](create-food-selection.md) |
| `POST` | `/api/me/food-searches/recommendation-exposures/{exposureId}/selections` | [추천 음식 선택 이벤트 저장](create-recommendation-selection.md) |

이벤트 규칙은 [검색 이력 이벤트 및 보존 정책](../../mvp/food-search-history/event-retention-policy.md)을 따른다.
