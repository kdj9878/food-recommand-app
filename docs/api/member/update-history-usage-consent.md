# 이력 활용 동의 변경

설정 화면에서 선택한 검색·행동 이력 활용 동의 또는 철회 상태를 반영한다.

```http
PUT /api/me/privacy/history-usage-consent
Authorization: Bearer {accessToken}
Content-Type: application/json

{
  "consented": true,
  "policyVersion": "privacy-v1"
}
```

- 동의할 때 `policyVersion`은 조회 API의 `currentPolicyVersion`과 일치해야 한다.
- 철회할 때는 `policyVersion`을 생략할 수 있다.
- 같은 정책에 대한 중복 동의는 최초 동의 시각을 유지한다.
- 중복 철회는 최초 철회 시각을 유지한다.
- 철회 이력이 없는 회원의 철회 요청도 성공한 미동의 상태를 반환한다.

## 성공 응답

`200 OK`

응답 형식은 [이력 활용 동의 조회](get-history-usage-consent.md)와 같다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `consented`가 누락됨 | 입력 검증 오류 메시지 |
| `400 Bad Request` | 동의 요청의 정책 버전이 현재 정책과 다름 | `유효하지 않은 이력 활용 동의 정책 버전입니다.` |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `400 Bad Request` | 정책 버전이 50자를 초과함 | 입력 검증 오류 메시지 |
| `401 Unauthorized` | Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 처리되지 않은 변경 오류 | `Internal server error.` |
