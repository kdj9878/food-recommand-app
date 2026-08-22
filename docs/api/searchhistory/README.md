# 검색 이력 API

| Method | Path | 문서 |
| --- | --- | --- |
| `POST` | `/api/me/food-searches` | [확정 검색 저장](create-food-search.md) |
| `POST` | `/api/me/food-searches/{searchSessionId}/selections` | [음식 선택 이벤트 저장](create-food-selection.md) |
| `POST` | `/api/me/food-searches/recommendation-exposures/{exposureId}/selections` | [추천 음식 선택 이벤트 저장](create-recommendation-selection.md) |

이벤트 규칙은 [검색 이력 이벤트 및 보존 정책](../../mvp/food-search-history/event-retention-policy.md)을 따른다.

모든 저장 API는 인증뿐 아니라 서버가 확인한 현재 정책의 이력 활용 동의를 요구한다.
미동의·철회·구버전 동의 회원의 요청은 성공 형식의 `recorded=false` 또는 노출 미발급으로
처리하며 저장소에 이벤트를 남기지 않는다. 이벤트별 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.
