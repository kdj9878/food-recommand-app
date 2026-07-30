# 음식 추천 흐름

## 게스트 추천

게스트는 회원 선호도 조회 없이 일반 추천 API를 호출한다. 추천 목록은 앱에서
최대 10개로 제한하고 첫 번째 음식부터 표시한다.

## 회원 개인화 추천

```text
추천 화면 로드
  → 회원 추천 조건 조회
  → 요리 유형·카테고리 필터 생성
  → 개인화 추천 API 호출
  → 음식 목록 + 추천 노출 ID 저장
```

`FoodRepository`가 `PersonalizedFoodRecommendationRepository`를 구현하면
노출 ID를 포함하는 개인화 API를 사용한다. 테스트나 대체 저장소가 확장 인터페이스를
지원하지 않으면 일반 추천 조회로 대체한다.

## 추천 화면 상태

`FoodRecommendationController`가 다음 상태를 관리한다.

- 현재 추천 음식 목록
- 현재 표시 위치
- 로딩 여부와 오류 메시지
- 추천 노출 ID
- 위치별 선택 이벤트 전송 상태

새 요청이 시작되면 요청 ID가 증가한다. 이전 요청의 성공 또는 실패가 늦게 도착하면
현재 추천 목록과 오류 상태를 덮어쓰지 않도록 무시한다.

## 음식 이동과 목록 초기화

- 좌우 제스처로 이전·다음 음식으로 이동한다.
- 목록 양 끝에서는 더 이동하지 않고 추천 목록 초기화 흐름을 사용한다.
- 새 추천 목록이 적용되면 현재 위치와 선택 이벤트 추적 상태를 초기화한다.
- 추천 목록 초기화 과정에서 준비된 전면 광고가 있으면 표시한다.

## 추천 음식 선택

개인화 추천 응답에 노출 ID가 있을 때만 다음 값을 저장한다.

- 추천 노출 ID
- 멱등 `eventId`
- 선택한 `foodId`
- 추천 목록의 0 기준 `position`

같은 위치의 중복 탭과 동시에 발생한 요청은 한 번만 전송한다. 실패 후 다시 선택하면
같은 이벤트 ID를 사용하고, 네트워크 실패 이벤트는 임시 큐에서 재전송한다.

## 추천과 검색 이력의 관계

앱은 검색 점수를 직접 계산하지 않는다. 검색 이력과 선택 이벤트를 서버에 전달하고,
백엔드가 집계한 개인화 결과를 추천 API로 조회한다. 점수 계산과 배치 정책은
[`../mvp/food-search-history/`](../mvp/food-search-history/recommendation-overview.md)
문서를 참고한다.

## 관련 문서

- [추천 API](../api/food/get-recommendations.md)
- [추천 조건 API](../api/member/get-recommendation-preferences.md)
- [추천 선택 저장 API](../api/searchhistory/create-recommendation-selection.md)
- [행동 이벤트 전송](behavior-event-delivery.md)
