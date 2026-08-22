# 추천 선호도 수정

```http
PATCH /api/me/profile/recommendation-preferences
Authorization: Bearer {accessToken}
Content-Type: application/json
```

## 요청

```json
{
  "cuisineTypeCodes": ["KR", "JP"],
  "categoryCodes": ["NOODLE"]
}
```

두 필드는 코드 집합이다. 현재 Controller에는 코드 존재 여부와 null에 대한 직접적인 Bean Validation 제약이 없다.

## 성공 응답

`200 OK`와 저장된 `cuisineTypeCodes`, `categoryCodes`를 반환한다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원 프로필을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 코드 집합이 `null`이거나 처리되지 않은 수정 오류 | `Internal server error.` |

현재 Controller에는 코드 존재 여부와 null 검증이 없으므로 잘못된 코드가 저장될 수 있으며, null 집합은 안정적인 `400` 계약을 제공하지 않는다.
