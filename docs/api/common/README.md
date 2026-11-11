# 공통 API 규약

`common` 모듈은 모든 모듈에 적용되는 요청 추적, 인증 헤더, 오류 응답 형식과 앱 버전 정책을 정의한다.

- [앱 버전 정책 조회](get-app-version-policy.md): `GET /api/app/version-policy?platform=ios`

## 앱 버전 헤더

모바일 앱은 로그인 전부터 모든 API 요청에 다음 헤더를 전달한다.

```http
X-App-Platform: ios
X-App-Version: 1.2.0
```

플랫폼은 `ios`, `android`, 버전은 빌드 번호 없는 `major.minor.patch`다.
서버 버전 차단을 활성화한 보호 경로는 최소 지원 버전 미만의 요청에 `426 Upgrade Required`를 반환한다.
헤더가 없거나 잘못된 경우도 차단하며 인증 오류로 처리하거나 토큰을 갱신하지 않는다.
정책 API와 OPTIONS 요청은 버전 차단 대상에서 제외한다.
설정과 점진적 활성화 절차는 [정책 API 문서](get-app-version-policy.md)를 따른다.

## Request ID

클라이언트는 요청에 `X-Request-Id`를 선택적으로 전달할 수 있다.

```http
X-Request-Id: client-request-123
```

- 값이 없으면 서버가 UUID를 생성한다.
- 앞뒤 공백은 제거한다.
- 100자를 초과하거나 줄 바꿈 문자를 포함하면 서버가 새 UUID로 대체한다.
- 최종 값은 모든 응답의 `X-Request-Id` 헤더로 반환한다.
- 오류 응답의 `requestId`와 서버 로그를 연결하는 데 사용할 수 있다.

## 인증 헤더

회원 인증이 필요한 API는 다음 헤더를 요구한다.

```http
Authorization: Bearer {accessToken}
```

형식이 잘못되었거나 유효하지 않은 액세스 토큰을 전달하면 `401 Unauthorized`를 반환한다.

현재 인증 Controller는 `Authorization`을 필수 요청 헤더로 선언한다. 헤더 자체가 누락된 경우에는 JWT 검증 전에 Spring 요청 바인딩이 실패하며, 전역 처리기의 일반 오류 응답으로 처리될 수 있다. 클라이언트는 인증 API 호출 시 헤더를 반드시 포함해야 한다.

## 공통 오류 응답

```json
{
  "timestamp": "2026-07-24T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed.",
  "requestId": "client-request-123",
  "fields": [
    {
      "field": "name",
      "message": "공백일 수 없습니다"
    }
  ]
}
```

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `timestamp` | string | 오류 응답 생성 시각 |
| `status` | integer | HTTP 상태 코드 |
| `error` | string | HTTP 오류 이름 |
| `message` | string | 클라이언트용 오류 메시지 |
| `requestId` | string 또는 null | 요청 추적 식별자 |
| `fields` | array | 필드 단위 검증 오류. 해당 사항이 없으면 빈 배열 |

## 공통 상태 코드

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | 요청 본문·파라미터 검증 실패 또는 잘못된 인자 |
| `401 Unauthorized` | 인증 헤더 또는 토큰 검증 실패 |
| `426 Upgrade Required` | 보호 API의 최소 지원 버전 미충족 또는 버전 헤더 누락·오류 |
| `500 Internal Server Error` | 처리되지 않은 서버 오류 |

처리되지 않은 오류의 상세 예외 메시지와 스택 트레이스는 응답에 노출하지 않는다.

## 인증 오류 메시지

제공된 Bearer 토큰 검증이 실패하면 `401 Unauthorized`와 다음 메시지 중 하나를 반환한다.

| 조건 | `message` |
| --- | --- |
| Bearer 형식이 아님 | `인증 토큰이 없습니다.` |
| JWT 구조가 올바르지 않음 | `인증 토큰 형식이 올바르지 않습니다.` |
| 서명이 일치하지 않음 | `인증 토큰 서명이 올바르지 않습니다.` |
| 만료됨 | `인증 토큰이 만료되었습니다.` |
| 회원 subject가 없음 | `인증 토큰에 회원 정보가 없습니다.` |
| 회원 subject가 UUID가 아님 | `인증 토큰의 회원 정보가 올바르지 않습니다.` |
| payload를 읽을 수 없음 | `인증 토큰 내용을 읽을 수 없습니다.` |

## 필드 검증 실패 예시

`@Valid` 요청 본문 검증이 실패하면 `400 Bad Request`를 반환한다.

```json
{
  "timestamp": "2026-07-24T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed.",
  "requestId": "client-request-123",
  "fields": [
    {
      "field": "name",
      "message": "공백일 수 없습니다"
    }
  ]
}
```

검증 메시지는 애플리케이션의 Jakarta Validation 메시지 설정과 실행 locale에 따라 달라질 수 있으므로 클라이언트 로직에서 문자열 자체를 분기 조건으로 사용하지 않는다.
