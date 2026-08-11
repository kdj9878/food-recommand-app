# 개인정보 선택 동의 조회

로그인 회원에게 현재 시행 중인 개인정보 선택 동의 문서와 결정 상태를 반환한다.

```http
GET /api/me/privacy/optional-consents
Authorization: Bearer {accessToken}
```

가입 필수 문서는 제외한다. 같은 유형에 여러 버전이 있으면 서버 현재 시각까지 시행된
최신 문서만 반환하며, 이전 버전에 동의했더라도 현재 버전에 결정하지 않았다면
`agreed=false`, `decidedAt=null`로 반환한다.

`HISTORY_USAGE`는 기존 이력 활용 동의 상태를 기준으로 반환하므로 추천 분기와 설정 화면의
동의 결과가 일치한다.

## 성공 응답

`200 OK`

```json
[
  {
    "documentId": "22222222-2222-2222-2222-222222222222",
    "type": "PERSONALIZED_ADS",
    "version": "ads-v1",
    "title": "맞춤형 광고 활용 동의",
    "contentUrl": "https://meochuri.xyz/privacy/ads-v1",
    "effectiveAt": "2026-08-01T00:00:00Z",
    "agreed": false,
    "decidedAt": null
  }
]
```

현재 선택 문서가 없으면 빈 배열을 반환한다. `contentHash`와 과거 결정 이력은 응답에
노출하지 않는다.

현재 문서가 등록되면 `GOOGLE_PROFILE`도 선택 동의 유형으로 반환한다. 이 항목은 Google
People API 성별·출생연도 추가 권한 요청과 연결된다.

## 응답 필드

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `documentId` | UUID | 변경 API에 사용할 현재 문서 ID |
| `type` | string | 선택 동의 유형 |
| `version` | string | 현재 문서 버전 |
| `title` | string | 화면 표시 제목 |
| `contentUrl` | string | 전문 HTTPS URL |
| `effectiveAt` | string | 현재 문서의 UTC 기준 시행 시각 |
| `agreed` | boolean | 현재 문서에 대한 유효한 동의 여부 |
| `decidedAt` | string 또는 null | 현재 문서에 마지막 결정을 기록한 UTC 시각 |

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 처리되지 않은 조회 오류 | `Internal server error.` |
