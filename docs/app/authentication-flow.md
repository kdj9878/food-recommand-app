# 인증 흐름

모바일에서는 로그인 초기화 전 `AppVersionGate`가 서버 버전 정책을 확인한다.
최소 지원 버전 미만 또는 정책 확인 실패 시 인증 요청을 보류한다.
실행 중 HTTP 426은 토큰 만료와 구분해 버전 정책을 재조회하며, Refresh API가
426을 반환해도 기존 토큰을 삭제하지 않고 `AppUpdateRequiredException`으로 전달한다.
자세한 제한·복귀 동작은 [앱 업데이트 안내](app-update-flow.md)를 따른다.

## 구성요소

| 구성요소 | 책임 |
| --- | --- |
| `GoogleSignInAuthenticator` | Google SDK 인증과 SSO 로그아웃 |
| `AppleSignInAuthenticator` | Apple SDK 인증, nonce 생성과 인증 결과 변환 |
| `ProviderSsoAuthenticator` | provider별 인증기 선택과 공통 로그아웃 연결 |
| `ApiAuthRepository` | 로그인, 회원가입, 프로필, 로그아웃 API 연결 |
| `AuthTokenRefreshService` | Refresh Token 회전과 동시 갱신 직렬화 |
| `AuthenticatedRequestExecutor` | 인증 요청의 401 처리와 한 번의 재시도 |
| `SecureAuthSessionStore` | Access Token, Refresh Token, 기기 ID 관리 |

## 앱 시작 시 세션 복원

```text
AppBootstrap
  → AuthRepository.restoreSession()
  → Refresh Token으로 토큰 쌍 회전
  → Access Token으로 회원 프로필 조회
  ├─ 성공: 로그인 프로필로 앱 시작
  ├─ 토큰 없음·세션 만료: 게스트로 앱 시작
  └─ 일시 장애·잘못된 응답: 세션 복원 실패 화면
```

세션 만료는 앱 시작 실패로 취급하지 않는다. 연결 실패처럼 다시 시도할 가치가
있는 오류만 `SessionRestoreException`으로 변환해 재시도 화면을 표시한다.

## 로그인과 회원가입

Google OAuth 설정은 Debug와 `crashlyticsTest` 빌드에서 `.env`, 일반 Profile/Release에서
`.env.prod`를 읽는다. 운영 파일이 없거나 Google 클라이언트 ID가 누락되면 초기화를
중단하며 개발 ID로 대체하지 않는다. iOS 운영 로그인 복귀 URL scheme은 같은
`.env.prod`의 `GOOGLE_REVERSED_CLIENT_ID`를 Xcode에서 읽는다.
앱의 `GOOGLE_SERVER_CLIENT_ID`와 해당 Backend의 검증 audience는 동일해야 한다.

1. Android에서는 Google SSO를, iOS에서는 사용자가 선택한 Google 또는 Apple SSO를 실행한다.
2. 사용자가 인증 화면을 취소하면 서버 요청 없이 종료한다.
3. 서버 로그인 응답의 `registered` 값을 확인한다.
4. 기존 회원이면 Access Token과 Refresh Token을 저장하고 추천 화면으로 이동한다.
5. 미가입 계정이면 SSO 계정 정보를 회원가입 화면에 전달한다.
6. 회원가입 완료 후 토큰 쌍과 회원 프로필을 저장한다.

토큰 쌍 중 하나라도 없거나 형식이 잘못되면 불완전한 세션을 저장하지 않는다.

Apple 인증은 매 시도마다 32자의 암호학적 난수 nonce를 만들고 SHA-256 값을 Apple SDK에
전달한다. 앱은 원문 nonce, ID Token과 authorization code를 인증 흐름 메모리에서만 유지해
Backend로 전송한다. Apple 가입 전에 authorization code가 만료되어 401이 반환되면 Apple
인증을 다시 실행하고 새 credential로 가입을 한 번만 재시도한다. Apple 회원에게는 Google
프로필 선택 동의를 표시하거나 적용하지 않는다.

## 인증 요청과 토큰 갱신

1. 메모리의 Access Token으로 요청한다.
2. API가 401을 반환하면 다른 동시 요청이 이미 토큰을 바꿨는지 확인한다.
3. 토큰이 바뀌지 않았다면 하나의 Refresh 요청을 공유해 토큰을 갱신한다.
4. 새 Access Token으로 원래 요청을 한 번만 재시도한다.
5. 새 토큰도 거부되면 로컬 세션을 삭제하고 세션 만료로 처리한다.

무한 재시도를 막기 위해 인증 API 요청은 토큰 갱신 후 정확히 한 번만 다시 보낸다.

## 로그아웃

- Access Token을 먼저 메모리에서 제거해 추가 인증 요청을 차단한다.
- Refresh 세션 무효화, 로컬 세션 삭제, SSO 로그아웃을 최선형 정리로 실행한다.
- 미전송 행동 이벤트를 제거해 다음 회원에게 이전 회원 이벤트가 귀속되지 않게 한다.
- 미리 읽어 둔 Refresh Token으로 서버 로그아웃을 시도한다.
- 서버 로그아웃 실패는 사용자의 로컬 로그아웃을 되돌리지 않는다.

## 회원 탈퇴

회원 탈퇴 API가 성공한 뒤 로그아웃과 같은 로컬 정리를 수행한다. 서버 탈퇴가
실패하면 사용자가 재시도할 수 있도록 현재 로컬 세션을 유지한다.

## 보안 경계

- Access Token은 메모리에만 보관한다.
- Refresh Token과 기기 ID는 OS 보안 저장소에 보관한다.
- 세션 삭제 전에 무효화 마커를 기록해 삭제 도중 앱이 종료돼도 자동 복원을 막는다.
- 자세한 저장 정책은 [로컬 저장소 정책](local-storage-policy.md)을 참고한다.
