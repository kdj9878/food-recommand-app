# 음식별 먹방 영상 조회

```http
GET /api/foods/{foodId}/mukbang-videos?sort=latest&page=0&size=10
```

인증은 필요하지 않다.

## Parameters

| 이름 | 위치 | 타입 | 필수 | 기본값 | 설명 |
| --- | --- | --- | --- | --- | --- |
| `foodId` | path | integer | 예 | - | 음식 식별자 |
| `sort` | query | string | 아니요 | `latest` | `latest`, `likes`, `views`; 대소문자 무관 |
| `page` | query | integer | 아니요 | `0` | 0 이상 |
| `size` | query | integer | 아니요 | `10` | 1 이상 50 이하 |

지원하지 않는 `sort` 값은 오류 대신 `latest`로 처리한다.

## 성공 응답

`200 OK`

```json
[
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
```

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | `page`가 0 미만 |
| `400 Bad Request` | `size`가 1 미만 또는 50 초과 |
| `400 Bad Request` | 숫자 파라미터를 선언된 타입으로 바인딩할 수 없음 |
| `500 Internal Server Error` | 처리되지 않은 영상 조회 오류 |

지원하지 않는 `sort`는 실패 응답을 만들지 않고 `latest`로 대체한다. 존재하지 않는 음식 ID는 현재 빈 영상 배열을 반환할 수 있다.
