# 개인정보 선택 동의 변경

로그인 회원이 화면에서 확인한 현재 선택 문서에 동의하거나 거부·철회한다.

```http
PUT /api/me/privacy/optional-consents/{documentId}
Authorization: Bearer {accessToken}
Content-Type: application/json

{
  "agreed": true
}
```

## 경로 변수와 요청 필드

| 이름 | 위치 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- | --- |
| `documentId` | path | UUID | 예 | 조회 API에서 받은 현재 선택 문서 ID |
| `agreed` | body | boolean | 예 | 동의는 `true`, 거부 또는 철회는 `false` |

- 필수 문서는 이 API로 변경할 수 없다.
- 구버전, 미래 시행 문서와 알 수 없는 문서 ID는 거부한다.
- 결정할 때마다 append-only 감사 이력을 추가한다.
- 현재 문서에 같은 결정을 반복하면 새 이력을 만들지 않고 기존 결정 시각을 반환한다.
- 문서 버전이 바뀌면 새 문서에 다시 결정해야 한다.
- `HISTORY_USAGE` 변경은 기존 이력 활용 동의 처리와 동기화한다. 철회하면 회원별 검색
  이력·선호도 집계 삭제와 Redis 캐시 무효화가 함께 수행된다.
- `GOOGLE_PROFILE` 동의 저장 후 앱은 Google People API 추가 권한을 요청하고 프로필을
  동기화한다. 권한 또는 동기화가 실패하면 앱에서 이전 동의 상태로 되돌린다. 철회가
  완료되면 서버의 성별과 출생연도를 `null`로 변경한다.

## 성공 응답

`200 OK`

```json
{
  "documentId": "22222222-2222-2222-2222-222222222222",
  "type": "PERSONALIZED_ADS",
  "version": "ads-v1",
  "title": "맞춤형 광고 활용 동의",
  "contentUrl": "https://meochuri.xyz/privacy/ads-v1",
  "effectiveAt": "2026-08-01T00:00:00Z",
  "agreed": true,
  "decidedAt": "2026-08-10T12:00:00Z"
}
```

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `agreed` 누락 | 입력 검증 오류 메시지 |
| `400 Bad Request` | `documentId`가 UUID 형식이 아님 | 요청 변환 오류 메시지 |
| `400 Bad Request` | 필수·구버전·미래·알 수 없는 문서 | `현재 변경 가능한 개인정보 선택 동의 문서가 아닙니다.` |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `400 Bad Request` | `HISTORY_USAGE` 문서 버전과 서버 정책 불일치 | `유효하지 않은 이력 활용 동의 정책 버전입니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 이력 활용 철회 후속 처리 등 서버 오류 | `Internal server error.` |

이력 활용 철회 실패 시 동의 결정 이력도 같은 트랜잭션에서 롤백되며 같은 요청으로
재시도할 수 있다.
