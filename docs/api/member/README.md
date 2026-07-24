# 회원 및 인증 API

현재 SSO 제공자는 `google`만 지원한다.

| Method | Path | 문서 |
| --- | --- | --- |
| `POST` | `/api/auth/sso/{provider}/login` | [SSO 로그인](login.md) |
| `POST` | `/api/auth/sso/{provider}/signup` | [SSO 회원 가입](signup.md) |
| `POST` | `/api/auth/sso/token/refresh` | [토큰 갱신](refresh-token.md) |
| `POST` | `/api/auth/sso/logout` | [로그아웃](logout.md) |
| `GET` | `/api/me/profile` | [프로필 조회](get-profile.md) |
| `PATCH` | `/api/me/profile` | [프로필 수정](update-profile.md) |
| `GET` | `/api/me/profile/recommendation-preferences` | [추천 선호도 조회](get-recommendation-preferences.md) |
| `PATCH` | `/api/me/profile/recommendation-preferences` | [추천 선호도 수정](update-recommendation-preferences.md) |
| `DELETE` | `/api/me` | [회원 탈퇴](delete-member.md) |
