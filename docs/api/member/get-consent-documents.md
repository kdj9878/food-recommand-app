# 현재 개인정보 동의 문서 조회

신규 회원의 필수·선택 동의 화면에 표시할 개인정보 문서를 조회한다.

```http
GET /api/privacy/consent-documents
```

가입 전 호출하는 공개 API이므로 인증 헤더가 필요하지 않다. 서버 현재 시각까지 시행된
문서 중 유형별 최신 버전을 반환하며, 아직 시행되지 않은 미래 문서는 제외한다.

## 성공 응답

`200 OK`

```json
[
  {
    "id": "11111111-1111-1111-1111-111111111111",
    "type": "SERVICE_TERMS",
    "version": "terms-v1",
    "title": "서비스 이용약관",
    "required": true,
    "effectiveAt": "2026-08-06T00:00:00Z",
    "contentUrl": "https://meochuri.xyz/terms/terms-v1"
  }
]
```

시행 중인 문서가 없으면 빈 배열을 반환한다. `id`는 이후 문서 결정 요청에서 사용자가 확인한
정확한 문서 버전을 지정하기 위한 값이다. `PRIVACY_PROCESSING`은 개인정보 처리방침 확인
문서이며 개인정보 처리의 법적 근거가 동의라는 의미가 아니다. 전문 무결성 검증용 `contentHash`는
서버 내부 감사 데이터이므로 응답에 노출하지 않는다.

## 응답 필드

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `id` | UUID | 정확한 문서 버전 식별자 |
| `type` | string | 동의 또는 고지 문서 유형 |
| `version` | string | 유형별 문서 버전 |
| `title` | string | 화면 표시 제목 |
| `required` | boolean | 가입·이용에 필수인 문서 여부 |
| `effectiveAt` | string | UTC 기준 시행 시각 |
| `contentUrl` | string | 전문을 확인할 HTTPS URL |

## 실패 응답

요청 파라미터와 인증이 없어 예상 가능한 `400`, `401` 응답은 없다. 조회 중 처리되지 않은
서버 오류는 공통 형식의 `500 Internal Server Error`로 반환한다.
