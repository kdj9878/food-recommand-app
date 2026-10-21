# 회원 및 인증 API

Backend의 SSO 요청, ID Token 검증과 authorization code 교환은 `google`, `apple`을 지원한다.
Apple refresh token 암호화 저장과 탈퇴 시 비동기 token 철회도 구현되어 있다. Flutter 앱은
iOS에서 Google과 Apple 로그인을 함께 표시하며, Android에서는 Google 로그인만 표시한다.

| Method | Path | 문서 |
| --- | --- | --- |
| `GET` | `/api/privacy/consent-documents` | [현재 개인정보 동의 문서 조회](get-consent-documents.md) |
| `GET` | `/api/me/privacy/required-consents` | [기존 회원 중요 필수 문서 재동의 대상 조회](get-required-consents.md) |
| `PUT` | `/api/me/privacy/required-consents` | [기존 회원 중요 필수 문서 재동의 저장](update-required-consents.md) |
| `POST` | `/api/auth/sso/{provider}/login` | [SSO 로그인](login.md) |
| `POST` | `/api/auth/sso/{provider}/signup` | [SSO 회원 가입](signup.md) |
| `POST` | `/api/auth/sso/token/refresh` | [토큰 갱신](refresh-token.md) |
| `POST` | `/api/auth/sso/logout` | [로그아웃](logout.md) |
| `GET` | `/api/me/profile` | [프로필 조회](get-profile.md) |
| `PATCH` | `/api/me/profile` | [프로필 수정](update-profile.md) |
| `GET` | `/api/me/profile/recommendation-preferences` | [추천 선호도 조회](get-recommendation-preferences.md) |
| `PATCH` | `/api/me/profile/recommendation-preferences` | [추천 선호도 수정](update-recommendation-preferences.md) |
| `GET` | `/api/me/privacy/history-usage-consent` | [이력 활용 동의 조회](get-history-usage-consent.md) |
| `PUT` | `/api/me/privacy/history-usage-consent` | [이력 활용 동의 변경](update-history-usage-consent.md) |
| `GET` | `/api/me/privacy/optional-consents` | [개인정보 선택 동의 조회](get-optional-consents.md) |
| `PUT` | `/api/me/privacy/optional-consents/{documentId}` | [개인정보 선택 동의 변경](update-optional-consent.md) |
| `DELETE` | `/api/me` | [회원 탈퇴](delete-member.md) |

중요 필수 문서 재동의가 남은 회원의 API 접근 제한과 예외 경로는
[재동의 미완료 회원 API 접근 제한](required-reconsent-access-control.md)을 따른다.

회원가입 필수 문서 중 `SERVICE_TERMS`는 이용약관 동의, `PRIVACY_PROCESSING`은 개인정보
처리방침 확인을 의미한다. `PRIVACY_PROCESSING` 결정 기록은 계정·기본 서비스 개인정보 처리의
포괄 동의로 사용하지 않는다.
