# 음식 상세 조회

```http
GET /api/foods/{foodId}
```

인증은 필요하지 않다.

## Path parameters

| 이름 | 타입 | 설명 |
| --- | --- | --- |
| `foodId` | integer | 음식 식별자 |

## 성공 응답

표준 음식 경로의 `imageUrl`은 항상 `/assets/images/foods/webp-v1/<slug>.webp`로 반환된다.
PNG는 로컬 원본 식별 경로이며 CloudFront의 PNG 파일을 요청하지 않는다.

`200 OK`

아래는 `FOOD_IMAGES_BASE_URL=https://images.example.com` 설정 예시다. 상대 `imageUrl`에 HTTPS origin을
결합한다. 예: `https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp`.
기존 HTTP(S) 절대 URL은 보존하며 다른 응답 필드는 바뀌지 않는다.

```json
{
  "id": 1,
  "name": "잔치국수",
  "cuisineType": "KR",
  "category": "NOODLE",
  "shortDescription": "따뜻한 멸치 육수의 국수",
  "description": "음식 상세 설명",
  "imageUrl": "https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp",
  "tags": ["HOT"],
  "videos": [],
  "aiRecipe": {
    "summary": "간단한 조리 설명",
    "serving": "2인분",
    "cookingTimeMinutes": 30,
    "difficulty": "쉬움",
    "sourceType": "AI",
    "ingredients": [{"name": "소면", "amount": "200g"}],
    "steps": ["육수를 준비한다.", "면을 삶는다."]
  }
}
```

`aiRecipe`는 레시피가 없으면 `null`일 수 있다. 음식을 찾지 못하면 현재 전역 예외 처리에 따라 `400 Bad Request`를 반환한다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 음식 ID에 해당하는 음식이 없음 | `음식 정보를 찾을 수 없습니다.` |
| `500 Internal Server Error` | 처리되지 않은 상세 조회 오류 | `Internal server error.` |

경로의 `foodId`를 숫자로 변환할 수 없는 요청은 Spring 바인딩 단계에서 실패한다. 현재 전역 예외 처리 계약상 세부 메시지를 안정적인 API 계약으로 간주하지 않는다.
