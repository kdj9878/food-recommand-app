# 현재 필수 개인정보 문서 동의

로그인 회원이 제한 화면에서 확인한 중요한 현재 필수 문서에 일괄 동의한다. 안내 대상으로 분류된
필수 문서 개정본은 기존 회원의 서비스 진입을 제한하지 않으며 이 API의 제출 대상에서 제외한다.

```http
PUT /api/me/privacy/required-consents
Authorization: Bearer {accessToken}
Content-Type: application/json

{
  "documentIds": [
    "33333333-3333-3333-3333-333333333333"
  ]
}
```

`documentIds`는 조회 API가 반환한 현재 동의 대상 전체와 정확히 일치해야 한다. 조회 후 새
문서 버전이 시행되거나 일부 ID가 누락되면 서버가 요청을 거부하므로 앱은 최신 목록을 다시
조회한다.

## 성공 응답

`204 No Content`

문서별 `AGREED` 결정과 서버 결정 시각을 append-only 이력으로 저장한다. 이미 현재 버전에
동의한 문서는 조회 목록에서 제외한다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `documentIds`가 비어 있거나 UUID 형식이 아님 | 입력 검증 오류 메시지 |
| `400 Bad Request` | 현재 동의 대상 누락, 구버전 또는 알 수 없는 ID 포함 | `현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.` |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 현재 시행 중인 필수 문서가 없음 | `Internal server error.` |
