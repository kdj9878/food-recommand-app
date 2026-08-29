# 기존 회원 중요 필수 문서 재동의 대상 조회

로그인 또는 세션 복원을 완료한 기존 회원에게 현재 중요 변경 재동의가 필요한 필수 문서를 조회한다.

```http
GET /api/me/privacy/required-consents
Authorization: Bearer {accessToken}
```

현재 필수 문서의 `existing_member_confirmation_version`과 같은 문서 유형·확인 정책 버전의
`AGREED` 이력이 없을 때만 반환한다. 확인 정책 버전이 없는 문서는 기존 회원 재동의 대상이 아니다.

## 성공 응답

`200 OK`

```json
[
  {
    "id": "22222222-2222-2222-2222-222222222222",
    "type": "SERVICE_TERMS",
    "version": "2026-09-01",
    "title": "서비스 이용약관",
    "required": true,
    "effectiveAt": "2026-08-31T15:00:00Z",
    "contentUrl": "https://meochuri.xyz/legal/terms/2026-09-01"
  }
]
```

대상이 없으면 빈 배열을 반환한다. 앱은 빈 배열이면 바로 서비스를 시작하고, 문서가 있으면
재동의 완료 전까지 회원 전용 기능 진입을 제한한다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `401 Unauthorized` | Access Token 누락·만료·위조 |
| `400 Bad Request` | 토큰의 회원이 없거나 비활성 상태 |
