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
  "tags": [{"code": "SPICY", "name": "매운맛"}]
}
```

## 실패 응답

명시적인 요청 파라미터와 인증이 없어 예상 가능한 `400`, `401` 응답은 없다. 옵션 조회 중 처리되지 않은 서버 오류는 공통 형식의 `500 Internal Server Error`로 반환한다.
