# 기존 회원 중요 필수 문서 재동의 저장

재동의 제한 화면에 표시된 현재 문서 전체의 동의 결정을 저장한다.

```http
PUT /api/me/privacy/required-consents
Authorization: Bearer {accessToken}
Content-Type: application/json

{
  "documentIds": ["22222222-2222-2222-2222-222222222222"]
}
```

서버는 회원 행을 잠근 뒤 현재 재동의 대상을 다시 계산한다. 제출 ID 집합이 현재 대상과 정확히
일치할 때만 `AGREED` 이력을 추가한다. 화면 조회 후 문서가 개정되거나 동시 요청이 먼저 저장된
경우 오래된 요청을 거부한다.

## 성공 응답

`204 No Content`

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | 문서 ID 목록 누락·빈 목록·현재 대상 불일치·비활성 회원 |
| `401 Unauthorized` | Access Token 누락·만료·위조 |

저장 실패 시 앱은 최신 재동의 대상을 다시 조회한다. 대상이 남아 있으면 최신 문서를 다시 표시하고,
대상이 없으면 앞선 요청이 성공한 것으로 보고 서비스 진입을 재개한다.
