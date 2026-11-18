# 검색 필터 옵션 조회

```http
GET /api/foods/search-options
```

인증은 필요하지 않다. 음식 검색 조건에 사용할 요리 유형, 카테고리 및 태그 옵션을 반환한다.

## 성공 응답

`200 OK`

```json
{
  "cuisineTypes": [{"code": "KR", "name": "한식"}],
  "categories": [{"code": "NOODLE", "name": "면"}],
  "tags": [{"code": "SPICY", "name": "매운맛", "groupCode": "FLAVOR"}]
}
```

## 태그 분류

태그의 `groupCode`는 `food_tag_options.group_code`에 저장된 관리용 분류다. 음식의 카테고리와 별개이며,
태그의 코드·이름은 기존 계약을 유지한다. Flutter의 기존 호출부는 추가 필드를 무시하고 코드·이름을 그대로 사용한다.

| groupCode | 표시 분류 |
| --- | --- |
| INGREDIENT | 주재료 |
| MEAL_CHARACTERISTICS | 식사 특징 |
| COOKING_METHOD | 조리 방식 |
| FLAVOR | 맛·향 |
| TEXTURE_TEMPERATURE | 식감·온도 |
| FOOD_FORM | 음식 형태 |
| SAUCE | 소스·곁들임 |
| DINING_CONTEXT | 식사 상황 |
| OTHER | 기타 |

신규 스키마는 [태그 분류 마이그레이션](../../database/food-tag-group.md)을 참고한다.

## 오류 응답

명시적인 요청 파라미터와 인증이 없어 예상 가능한 `400`, `401` 응답은 없다. 옵션 조회 중 처리되지 않은 서버 오류는 공통 형식의 `500 Internal Server Error`로 반환한다.
