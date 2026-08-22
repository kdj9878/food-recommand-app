# Google 프로필 정보 활용 정책

## 1. 처리 목적과 선택 동의

성별과 출생연도는 추천 품질 개선을 위한 선택 프로필 정보이다. 회원가입이나 기본 서비스에
필요하지 않으며 사용자가 직접 입력하는 화면을 제공하지 않는다.

- 동의 유형: `GOOGLE_PROFILE`
- OAuth 범위: `user.gender.read`, `user.birthday.read`
- 조회 API: Google People API `people/me`
- 요청 필드: `genders,birthdays`
- 저장 값: `M` 또는 `F` 성별 코드, 연도가 공개된 생일의 출생연도

Google 계정이 성별을 `unspecified` 또는 사용자 정의 값으로 반환하면 성별을 저장하지 않는다.
`user.birthday.read` 권한과 `birthdays` 필드는 정확한 생년월일을 반환할 수 있지만 앱은 응답을
메모리에서 변환한 뒤 출생연도만 서버에 전달한다. 월·일과 응답 metadata는 저장하거나 로그에
기록하지 않는다. 생일에 연도가 없으면 월·일을 저장하지 않고 출생연도도 저장하지 않는다.

## 2. 처리 흐름

```text
선택 동의
  → Google 추가 권한 요청
  → People API에서 현재 계정의 성별·생일 조회
  → 허용된 값만 성별 코드·출생연도로 변환
  → 회원 프로필 저장
```

로그인용 기본 Google 권한과 People API 추가 권한을 분리한다. 추가 권한은 사용자가 선택
동의를 활성화한 동작에서만 요청한다. 권한 거부, API 실패 또는 프로필 저장 실패가 발생하면
동의 상태를 직전 값으로 되돌린다.

## 3. 철회와 재동의

- 철회 시 서버 회원 프로필의 성별과 출생연도 삭제
- 철회 후 People API 신규 요청 중단
- 재동의 시 Google 권한을 다시 확인하고 현재 Google 프로필 값으로 동기화
- 이전에 삭제된 값의 복구 또는 자체 추정 금지

Google 계정에서 앱 권한을 별도로 철회한 경우 다음 동기화 요청은 실패할 수 있다. 앱은 해당
실패를 동의 완료로 표시하지 않는다.

## 4. 운영 점검

- [x] Google Cloud Console에서 People API 활성화
- [x] OAuth 동의 화면에 birthday·gender 범위와 목적 등록
- [x] 민감한 범위 검증 또는 앱 심사 필요 여부 확인
  - Google Cloud Console에서 `user.birthday.read`, `user.gender.read`가 민감하지 않은 범위로 분류됨
  - 앱에서 사용하지 않는 `youtube.force-ssl` 민감 범위 제거 완료
  - 현재 OAuth 동의 화면에 민감한 범위와 제한된 범위가 없어 별도 범위 검증과 보안평가 불필요
  - App Store·Google Play의 개인정보 신고와 로그인 정책 심사는 별도 출시 점검으로 유지
- [x] 성별 미설정·사용자 정의 값과 생일 연도 미공개 People API fixture 응답 변환 테스트
- [x] 동의 철회 후 DB의 `gender`, `birth_year`가 `NULL`인지 확인
- [x] 개인정보 처리방침과 스토어 신고에 Google People API 처리 반영

## 5. 참고 자료

- [People API people.get](https://developers.google.com/people/api/rest/v1/people/get)
- [Google Sign-In 추가 API 권한](https://developers.google.com/identity/sign-in/ios/api-access)
