# 프로필 수정

```http
PATCH /api/me/profile
Authorization: Bearer {accessToken}
Content-Type: application/json
```

## 요청

```json
{"name": "새이름", "gender": null, "birthYear": null}
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `name` | string | 예 | 공백 불가, 최대 10자 |
| `gender` | string 또는 null | 아니요 | 앱은 동의 후 People API 값 `M`·`F` 또는 미공개 시 `null` 전달 |
| `birthYear` | integer 또는 null | 아니요 | 앱은 동의 후 People API 공개 연도 또는 미공개 시 `null` 전달 |

## 성공 응답

`200 OK`와 수정된 `name`, `gender`, `birthYear`를 반환한다.

앱의 프로필 변경 화면은 `name`만 직접 입력받고 기존 Google 프로필 값을 함께 전달한다.
성별과 출생연도는 `GOOGLE_PROFILE` 선택 동의 처리에서만 변경한다.
동의 철회 시에는 선택 동의 변경 API의 서버 트랜잭션에서 두 값을 삭제한다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `name`이 공백·누락 또는 10자 초과 | `Validation failed.` |
| `400 Bad Request` | `gender`가 `M`, `F`, `null` 이외의 값 | `Validation failed.` |
| `400 Bad Request` | 활성 회원 프로필을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 처리되지 않은 프로필 수정 오류 | `Internal server error.` |
