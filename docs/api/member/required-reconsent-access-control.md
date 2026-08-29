# 재동의 미완료 회원 API 접근 제한

중요 필수 문서 재동의가 남은 회원은 재동의를 완료하기 전까지 회원 전용 API를 사용할 수 없다.
Flutter 화면 우회, 이전 앱 버전 또는 직접 API 호출에도 같은 정책을 적용한다.

## 제한 범위

- `/api/me`와 `/api/me/**`
- 인증 헤더가 있는 `/api/foods/recommendations`

인증 헤더가 없는 공통 추천과 그 밖의 공개 음식 조회 API는 제한하지 않는다.

## 허용 경로

| 메서드 | 경로 | 허용 이유 |
| --- | --- | --- |
| `GET` | `/api/me/profile` | Refresh Token 세션 복원 후 재동의 화면 구성 |
| `GET` | `/api/me/privacy/required-consents` | 현재 재동의 대상 조회 |
| `PUT` | `/api/me/privacy/required-consents` | 재동의 결정 저장 |
| `DELETE` | `/api/me` | 재동의를 원하지 않는 회원의 탈퇴 권리 보장 |
| `POST` | `/api/auth/sso/logout` | 인증 세션 종료 |

## 제한 응답

`403 Forbidden`

```json
{
  "timestamp": "2026-08-29T04:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "중요 약관 재동의가 필요합니다.",
  "requestId": "request-id",
  "fields": []
}
```

`401 Unauthorized`는 Access Token 누락·만료·위조를 의미하며 재동의 접근 제한과 구분한다.
