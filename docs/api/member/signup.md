# SSO 회원 가입

```http
POST /api/auth/sso/{provider}/signup
Content-Type: application/json
```

## 요청

```json
{
  "idToken": "google-id-token",
  "deviceId": "device-installation-id",
  "platform": "ios",
  "requiredConsentDocumentIds": [
    "11111111-1111-1111-1111-111111111111"
  ]
}
```

`requiredConsentDocumentIds`에는
[현재 개인정보 동의 문서 조회](get-consent-documents.md) 응답에서 `required=true`인 모든
문서의 `id`를 전달한다. 필드명은 API 호환성을 위해 유지하며, 서비스 이용약관에 대한 동의와
개인정보 처리방침에 대한 확인을 함께 나타낸다. 서버는 회원가입 처리 시점의 현재 필수 문서
집합과 정확히 일치하는지 다시 검증한다. 구버전, 알 수 없는 ID, 필수 문서 누락이 있으면 회원과
세션을 저장하지 않는다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 필수 필드 누락 또는 필드 길이·패턴 위반 | `Validation failed.` |
| `400 Bad Request` | 현재 필수 문서 누락, 구버전 또는 알 수 없는 문서 ID 포함 | `현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.` |
| `401 Unauthorized` | 지원하지 않는 SSO 제공자 | `지원하지 않는 SSO 제공자입니다.` |
| `401 Unauthorized` | ID token 검증 실패 | `SSO ID Token이 올바르지 않습니다.` |
| `401 Unauthorized` | Apple authorization code 만료·재사용·교환 거부 | `Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.` |
| `503 Service Unavailable` | Apple 공개키 조회 일시 장애 | `Apple 로그인 서비스에 연결할 수 없습니다.` |
| `503 Service Unavailable` | Apple token API 연결·서버·응답 오류 | `Apple 로그인 서비스에 연결할 수 없습니다.` |
| `500 Internal Server Error` | 서버에 현재 시행 중인 필수 문서가 설정되지 않음 | `Internal server error.` |
| `500 Internal Server Error` | 이미 가입된 활성 회원 또는 처리되지 않은 가입 오류 | `Internal server error.` |

현재 중복 가입은 `IllegalStateException`으로 처리되어 구체적인 원인이 응답에 노출되지 않는다.

| 필드 | 타입 | 필수 | 제약 |
| --- | --- | --- | --- |
| `idToken` | string | 예 | 공백 불가, 최대 8 KiB |
| `authorizationCode` | string | Apple만 예 | 최대 2 KiB, Google 요청에는 포함하지 않음 |
| `rawNonce` | string | Apple만 예 | 32~128자, Google 요청에는 포함하지 않음 |
| `deviceId` | string | 예 | 공백 불가, 최대 100자 |
| `platform` | string | 예 | Google은 `android` 또는 `ios`, Apple은 `ios` |
| `requiredConsentDocumentIds` | UUID[] | 예 | 현재 필수 문서 ID 전체, `null` 원소 불가 |

## 성공 응답

`200 OK`

```json
{
  "gender": null,
  "birthYear": null,
  "accessToken": "access-token",
  "refreshToken": "refresh-token",
  "accessTokenExpiresIn": 1800,
  "refreshTokenExpiresIn": 2592000
}
```

앱은 별도 회원 정보 입력 없이 검증된 provider `sub`로 가입한다. Google 가입 후
`GOOGLE_PROFILE` 선택 동의가 저장되면 Google People API 추가 권한을 요청하고 프로필 수정
API로 동기화한다. Apple 가입에는 `GOOGLE_PROFILE` 동의를 적용하지 않는다.

회원 프로필, 필수 문서별 `AGREED` 결정 이력과 Refresh Token은 하나의 트랜잭션에서 저장된다.
`PRIVACY_PROCESSING`의 `AGREED`는 개인정보 처리방침 확인 기록이며 개인정보 처리의 포괄 동의를
뜻하지 않는다. 필수 문서 검증이나 세션 발급이 실패하면 회원 생성·재활성화와 결정 이력도 함께
롤백된다.
