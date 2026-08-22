# 추천 선호도 조회

```http
GET /api/me/profile/recommendation-preferences
Authorization: Bearer {accessToken}
```

## 성공 응답

`200 OK`

```json
{
  "cuisineTypeCodes": ["KR", "JP"],
  "categoryCodes": ["NOODLE"]
}
```

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원 프로필을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 처리되지 않은 선호도 조회 오류 | `Internal server error.` |
