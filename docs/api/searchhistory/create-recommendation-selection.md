# 추천 음식 선택 이벤트 저장

동의 확인부터 선택 저장 커밋까지 철회와 같은 회원 행 잠금을 유지한다. 철회가 먼저
완료되면 `recorded=false`로 응답하며, 저장이 먼저 완료됐으면 철회가 해당 이력도 삭제한다.

인증된 개인화 추천 응답에서 회원이 선택한 음식을 멱등하게 저장한다.

```http
POST /api/me/food-searches/recommendation-exposures/{exposureId}/selections
Authorization: Bearer {accessToken}
Content-Type: application/json
```

`exposureId`는 음식 추천 API의 `X-Recommendation-Exposure-Id` 응답 헤더 값이다.

## 요청

```json
{
  "eventId": "56c76c4d-53f2-4ac4-98a7-b7a17643426e",
  "foodId": 42,
  "position": 0
}
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `eventId` | UUID | 예 | 클라이언트가 선택 시점에 한 번 생성한 멱등 키 |
| `foodId` | integer | 예 | 1 이상, 해당 노출에 포함된 음식 |
| `position` | integer | 예 | 추천 응답 내 0부터 시작하는 위치 |

## 성공 응답

신규 저장과 동일 payload 재요청 모두 `200 OK`를 반환한다.

```json
{
  "eventId": "56c76c4d-53f2-4ac4-98a7-b7a17643426e",
  "duplicate": false,
  "occurredAt": "2026-07-28T12:00:00Z",
  "recorded": true
}
```

현재 정책의 이력 활용에 동의하지 않은 회원은 추천 선택을 저장하지 않는다. 이전에
발급된 노출 ID로 재전송하더라도 서버가 동의를 다시 확인하고 다음 응답을 반환한다.

```json
{
  "eventId": "56c76c4d-53f2-4ac4-98a7-b7a17643426e",
  "duplicate": false,
  "occurredAt": null,
  "recorded": false
}
```

앱은 미저장 응답을 성공으로 처리해 미전송 임시 큐에서 이벤트를 제거한다.
전체 수집 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 필수 필드 누락 또는 숫자 제약 위반 | `Validation failed.` |
| `400 Bad Request` | 노출 ID, 회원, 음식과 위치가 일치하지 않음 | `추천 노출 이벤트를 찾을 수 없습니다.` |
| `400 Bad Request` | 같은 `eventId`를 다른 선택에 재사용 | `같은 이벤트 ID가 다른 추천 선택 요청에 사용되었습니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | DB 저장 등 처리되지 않은 서버 오류 | `Internal server error.` |
