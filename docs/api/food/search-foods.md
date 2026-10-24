# 음식 검색

```http
GET /api/foods/search?query=국수&cuisineTypeCodes=KR&categoryCodes=NOODLE&tagCodes=HOT
```

인증은 필요하지 않다.

## Query parameters

| 이름 | 타입 | 필수 | 기본값 | 설명 |
| --- | --- | --- | --- | --- |
| `query` | string | 아니요 | 빈 문자열 | 음식 이름에 포함될 검색어 |
| `cuisineTypeCodes` | string[] | 아니요 | 없음 | 하나 이상 일치할 요리 유형 |
| `categoryCodes` | string[] | 아니요 | 없음 | 하나 이상 일치할 카테고리 |
| `tagCodes` | string[] | 아니요 | 없음 | 음식이 모두 포함해야 하는 태그 |

최대 20개를 음식 이름 오름차순으로 반환한다. 조건이 없으면 전체 음식 중 앞선 20개를 반환한다. 이 API 호출 자체는 확정 검색 이력으로 저장되지 않는다.

## 성공 응답

표준 음식 경로의 `imageUrl`은 항상 `/assets/images/foods/webp-v1/<slug>.webp`로 반환된다.
PNG는 로컬 원본 식별 경로이며 CloudFront의 PNG 파일을 요청하지 않는다.

`200 OK`

아래는 `FOOD_IMAGES_BASE_URL=https://images.example.com` 설정 예시다. 상대 `imageUrl`에 HTTPS origin을
결합한다. 예: `https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp`.
기존 HTTP(S) 절대 URL은 보존한다.

```json
[
  {
    "id": "1",
    "cuisineType": "KR",
    "category": "NOODLE",
    "name": "잔치국수",
    "shortDescription": "따뜻한 멸치 육수의 국수",
    "imageUrl": "https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp"
  }
]
```

결과가 없으면 빈 배열을 반환한다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | 요청 파라미터를 선언된 타입으로 바인딩할 수 없음 |
| `500 Internal Server Error` | 처리되지 않은 검색 오류 |

현재 검색어 길이와 필터 코드 존재 여부는 Controller에서 직접 검증하지 않는다.
