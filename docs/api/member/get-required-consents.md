# 동의가 필요한 필수 개인정보 문서 조회

로그인 회원이 아직 동의하지 않은 현재 버전의 필수 개인정보 문서를 반환한다.

```http
GET /api/me/privacy/required-consents
Authorization: Bearer {accessToken}
```

서버는 유형별 최신 시행 문서 중 필수 문서이면서 기존 회원 확인 대상으로 분류된 문서만 확인한다.
같은 유형의 이전 버전에 동의한 이력은 중요한 변경으로 분류된 현재 버전 동의로 승계하지 않는다.
오탈자나 권리·의무에 영향이 없는 설명 보완으로 분류된 버전은 기존 회원의 서비스 진입을
제한하지 않는다. 신규 회원은 중요도와 관계없이 가입 시점의 현재 필수 문서 전체를 확인한다.

## 성공 응답

`200 OK`

```json
[
  {
    "id": "33333333-3333-3333-3333-333333333333",
    "type": "SERVICE_TERMS",
    "version": "terms-v2",
    "title": "서비스 이용약관",
    "required": true,
    "effectiveAt": "2026-08-10T00:00:00Z",
    "contentUrl": "https://meochuri.xyz/terms/terms-v2"
  }
]
```

현재 필수 문서에 모두 동의했다면 빈 배열을 반환한다. 앱은 목록이 비어 있지 않으면 기본
서비스 진입 전에 필수 동의 제한 화면을 표시한다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 현재 시행 중인 필수 문서가 없음 | `Internal server error.` |
