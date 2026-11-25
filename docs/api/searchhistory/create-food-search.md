# 확정 검색 저장

사용자가 명시적으로 확정한 음식 검색을 저장한다. 입력 중 자동 검색과 필터 미리보기 요청에서는 호출하지 않는다.

```http
POST /api/me/food-searches
Authorization: Bearer {accessToken}
Content-Type: application/json
```

## 요청

```json
{
  "query": "라멘",
  "cuisineTypeCodes": ["JP"],
  "categoryCodes": ["NOODLE"],
  "tagCodes": ["HOT"],
  "resultCount": 5
}
```

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `query` | string 또는 null | 아니요 | 최대 100자 |
| `cuisineTypeCodes` | string[] | 아니요 | 각 코드 공백 불가, 최대 50자 |
| `categoryCodes` | string[] | 아니요 | 각 코드 공백 불가, 최대 50자 |
| `tagCodes` | string[] | 아니요 | 각 코드 공백 불가, 최대 50자 |
| `resultCount` | integer | 예 | 0 이상 |

필터 목록을 생략하거나 `null`로 전달하면 빈 집합으로 처리한다. 검색어와 모든 필터가 비어 있으면 저장할 수 없다.

## 성공 응답

신규 검색과 5분 내 중복 검색 모두 `200 OK`를 반환한다.

```json
{
  "searchSessionId": "8cd6245a-9f5c-4f3c-9b81-f28bf0ff5134",
  "duplicate": false,
  "searchedAt": "2026-07-25T12:00:00Z",
  "recorded": true
}
```

- 신규 조건이면 `duplicate`는 `false`이며 DB에 검색 세션을 한 번 저장한다.
- 동일 회원과 동일 검색 조건의 Redis 키가 5분 안에 존재하면 `duplicate`는 `true`이고 기존 세션 ID와 최초 검색 시각을 반환한다.
- Redis 장애 시 중복 판정을 생략하고 새 세션을 DB에 한 번 저장하며 `duplicate`는 `false`이다.

현재 정책의 이력 활용에 동의하지 않은 회원에게도 검색 화면 흐름을 막지 않도록
`200 OK`를 반환하지만 이력을 저장하지 않는다.

```json
{
  "searchSessionId": null,
  "duplicate": false,
  "searchedAt": null,
  "recorded": false
}
```

클라이언트는 `recorded=false`이면 검색 세션을 보관하거나 선택 이벤트를 연결하지 않는다.
서버는 클라이언트가 전달한 동의 상태와 관계없이 현재 동의를 다시 확인한다.
동의 확인부터 저장 커밋까지 철회와 같은 회원 행 잠금을 유지한다. 철회가 먼저 완료된
동시 요청은 `recorded=false`로 응답하며, 저장이 먼저 완료됐으면 철회가 해당 이력도 삭제한다.
전체 수집 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `resultCount`가 음수 또는 필드 검증 실패 | `Validation failed.` |
| `400 Bad Request` | 검색어와 모든 필터가 비어 있음 | `검색어 또는 검색 필터가 하나 이상 필요합니다.` |
| `400 Bad Request` | 필터 코드 형식 또는 직렬화 길이 위반 | 도메인 검증 메시지 |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | DB 저장 등 처리되지 않은 서버 오류 | `Internal server error.` |
