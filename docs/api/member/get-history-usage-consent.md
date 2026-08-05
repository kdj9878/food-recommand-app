# 이력 활용 동의 조회

설정 화면에 표시할 검색·행동 이력 활용 동의 상태와 현재 정책 버전을 조회한다.

```http
GET /api/me/privacy/history-usage-consent
Authorization: Bearer {accessToken}
```

동의 정보가 없는 기존 회원은 `consented=false`로 반환한다. 마지막으로 동의한 정책과
현재 정책이 다르면 기존 상태가 `CONSENTED`여도 `consented=false`로 반환한다.

`consented`는 저장된 상태만 복사한 값이 아니라 현재 정책 버전까지 검증한 결과다.
클라이언트는 로컬에 저장한 동의 값보다 이 응답을 우선하며, 정책 전체 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 성공 응답

`200 OK`

```json
{
  "consented": true,
  "policyVersion": "privacy-v1",
  "currentPolicyVersion": "privacy-v1",
  "agreedAt": "2026-08-02T00:00:00Z",
  "withdrawnAt": null,
  "updatedAt": "2026-08-02T00:00:00Z"
}
```

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원 프로필을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 처리되지 않은 조회 오류 | `Internal server error.` |
