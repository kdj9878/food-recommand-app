# 좋아요 음식 목록 조회

```http
GET /api/me/liked-foods
Authorization: Bearer {accessToken}
```

좋아요를 추가한 시각의 역순으로 음식 목록을 반환한다.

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
    "id": 1,
    "name": "잔치국수",
    "cuisineType": "KR",
    "category": "NOODLE",
    "shortDescription": "따뜻한 멸치 육수의 국수",
    "description": "음식 상세 설명",
    "imageUrl": "https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp",
    "tags": ["HOT"],
    "videos": [
      {
        "title": "영상 제목",
        "creator": "채널 이름",
        "uploadedAgo": "2일 전",
        "likes": "1.2만",
        "views": "10만",
        "thumbnailUrl": "https://example.com/thumbnail.jpg",
        "videoUrl": "https://example.com/video"
      }
    ]
  }
]
```

좋아요가 없으면 빈 배열을 반환한다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 |
| `500 Internal Server Error` | 처리되지 않은 좋아요 목록 조회 오류 |

인증 오류의 구체적인 메시지는 [공통 API 규약](../common/README.md#인증-오류-메시지)을 따른다.
