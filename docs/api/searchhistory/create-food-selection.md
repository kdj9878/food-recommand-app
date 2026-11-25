# 음식 선택 이벤트 저장

인증된 회원이 자신의 확정 검색 결과에서 음식을 선택한 이벤트를 저장한다. 단순 노출이나 검색 결과와 무관한 음식 이동에서는 호출하지 않는다.

동의 잠금·검색 세션 소유권 확인·저장은 하나의 독립 트랜잭션에서 처리한다. 철회가 먼저
완료되면 `recorded=false`로 응답하며, 저장이 먼저 완료됐으면 철회가 해당 이력도 삭제한다.

```http
POST /api/me/food-searches/{searchSessionId}/selections
Authorization: Bearer {accessToken}
Content-Type: application/json
```

## 경로 변수

| 변수 | 타입 | 설명 |
| --- | --- | --- |
| `searchSessionId` | UUID | 선택이 발생한 확정 검색 세션 식별자 |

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
| `foodId` | integer | 예 | 1 이상 |
| `position` | integer | 예 | 검색 결과 내 0부터 시작하는 노출 위치 |

재시도할 때는 최초 요청과 같은 `eventId`, `searchSessionId`, `foodId`, `position`을 전송해야 한다. 발생 시각은 클라이언트가 전달하지 않으며 서버 시각을 사용한다.

## 성공 응답

신규 저장과 동일 이벤트 재요청 모두 `200 OK`를 반환한다.

```json
{
  "eventId": "56c76c4d-53f2-4ac4-98a7-b7a17643426e",
  "duplicate": false,
  "occurredAt": "2026-07-27T12:00:00Z",
  "recorded": true
}
```

- 최초 저장이면 `duplicate`는 `false`이다.
- 같은 회원의 동일 `eventId`와 동일 payload 재요청이면 추가 저장하지 않고 `duplicate`를 `true`로 반환한다.
- 동시 재요청도 DB의 `(member_id, event_id)` 유일 제약으로 한 건만 저장한다.
- `occurredAt`은 최초 저장 시 서버가 기록한 시각이며 멱등 재요청에서도 바뀌지 않는다.

현재 정책의 이력 활용에 동의하지 않은 회원은 이벤트를 저장하지 않고 다음과 같이
응답한다. 앱은 이를 성공으로 처리해 미전송 임시 큐에서 해당 이벤트를 제거한다.

```json
{
  "eventId": "56c76c4d-53f2-4ac4-98a7-b7a17643426e",
  "duplicate": false,
  "occurredAt": null,
  "recorded": false
}
```

미동의 여부는 서버에서 다시 확인하며 검색 세션과 이벤트 저장소를 조회하지 않는다.
전체 수집 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 필수 필드 누락, UUID 형식 오류 또는 숫자 제약 위반 | `Validation failed.` 또는 요청 변환 오류 메시지 |
| `400 Bad Request` | 검색 세션이 없거나 요청 회원의 세션이 아님 | `검색 세션을 찾을 수 없습니다.` |
| `400 Bad Request` | 동일 `eventId`를 다른 세션·음식·위치에 재사용 | `같은 이벤트 ID가 다른 음식 선택 요청에 사용되었습니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | DB 저장 등 처리되지 않은 서버 오류 | `Internal server error.` |

## 데이터 보존

원본 선택 이벤트는 이벤트 정책에 따라 90일간 보존한다. 실제 만료 데이터 삭제 작업은 별도의 retention 배치에서 수행한다.
