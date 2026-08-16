# 스토어 데이터 신고 점검표

## 1. 사용 방법

이 문서는 2026-08-14 소스와 현재 의존성 잠금 파일 기준의 신고 후보이다. 스토어 콘솔에 그대로
복사하는 정답표가 아니다. Apple은 앱 자체 코드뿐 아니라 포함된 제3자 SDK의 처리를 함께
신고하도록 요구한다.

출시 빌드마다 다음 순서로 점검한다.

1. 제출할 iOS 빌드의 SDK 버전, Privacy Manifest와 콘솔 설정 확정
2. 앱 자체 서버·로컬 처리와 [데이터 인벤토리](data-inventory.md) 대조
3. Google Sign-In, Google Mobile Ads와 Firebase의 최신 데이터 공개 문서 대조
4. 필수·선택 수집, 사용자 연결 여부, 광고 추적 여부를 플랫폼별로 판정
5. 처리방침 공개 URL과 앱 내 접근 경로 확인 후 스토어 초안 저장
6. 실제 네트워크 요청과 동의 철회 테스트 후 제출

## 2. 출시 플랫폼과 구현 범위

출시 대상은 iOS 15.0 이상의 iPhone과 iPad다. Android는 출시 계획이 없으므로 현재
Google Play Data Safety 신고와 Android SDK 동작 검토 범위에서 제외한다.

| 항목 | iOS 구현 | 신고 영향 |
| --- | --- | --- |
| Google 로그인 | 포함 | 계정 식별자 신고 검토 |
| Google People API | 선택 동의 시 포함 | 성별·생년월일 응답을 선택 수집하고 월·일은 앱 메모리에서 폐기, 출생연도만 계정에 연결하여 저장, 제3자 공유·추적 없음 |
| Google Mobile Ads | 포함 | 비맞춤형 광고도 SDK 자동 수집·공유 항목 신고 필요 |
| 맞춤형 광고 선택 동의 | 포함 | 선택 수집 여부와 광고 목적 구분 |
| 광고 식별자 제어 | ATT 권한 요청·사용 설명 없음, release 빌드의 앱 직접 조회 없음. SDK의 앱·개발자 범위 식별자는 처리 가능 | IDFA 기반 추적은 현재 미사용, Device ID 수집·연결과 광고 사업자 공유는 신고 후보에 포함 |
| Firebase Crashlytics | 기본 비활성화, 선택 동의 시 수집, 미전송 보고서 삭제 구현 | 충돌·기기·설치·세션 식별 정보와 실제 수집 목적을 iOS App Privacy에 반영 |

## 3. App Store App Privacy 후보

Apple은 계정뿐 아니라 기기나 제3자 파트너가 식별할 수 있는 데이터도 `Linked to You`로
판정할 수 있다. 아래 `연결`과 `추적` 열은 보수적 후보이며 실제 SDK 설정 확인 후 제출한다.

| Apple 데이터 유형 | 현재 처리 근거 | 목적 후보 | 연결 후보 | 추적 후보 | 필수·선택 및 확인사항 |
| --- | --- | --- | --- | --- | --- |
| Contact Info / Email Address | Google 이메일 | App Functionality | 예 | 아니요 | 로그인 계정 식별에 사용 |
| Identifiers / User ID | 회원 UUID, Google 외부 ID | App Functionality | 예 | 아니요 | 계정·세션·동의 증명 |
| Identifiers / Device ID | 앱 생성 기기 ID, Firebase·광고 SDK 식별자 | App Functionality, Third-Party Advertising, Analytics | 예 후보 | 맞춤형 광고 시 예 후보 | 자체 ID와 SDK ID를 분리 검토 |
| Search History | 앱 내 검색어·조건 | Product Personalization, App Functionality | 예 | 아니요 | 이력 활용 동의 시에만 서버 저장 |
| Usage Data / Product Interaction | 좋아요, 음식 선택, 추천 노출·선택, 광고 상호작용 | App Functionality, Product Personalization, Third-Party Advertising, Analytics | 예 후보 | 광고 SDK 처리 시 예 후보 | 앱 기능 이력과 광고 SDK 자료를 분리 검토 |
| Usage Data / Advertising Data | 노출된 광고와 상호작용 | Third-Party Advertising | SDK 확인 | 맞춤형 광고 시 예 후보 | 비맞춤형 광고에서도 SDK 처리 확인 |
| Diagnostics / Crash Data | Crashlytics 충돌 스택·예외 메시지·충돌 시각 | App Functionality | 기기 연결 | 아니요 | 오류·진단 동의 시에만 수집, 설치·세션 식별자와 연결 |
| Diagnostics / Other Diagnostic Data | Crashlytics 앱·OS·기기·실행 정보 | App Functionality | 기기 연결 | 아니요 | 오류·진단 동의 시에만 수집 |
| Diagnostics / Performance Data | 광고 SDK 진단 정보 | App Functionality, Third-Party Advertising | 기기 연결 후보 | SDK 확인 | 광고 SDK 최신 공개 문서 대조 |
| Other Data / Other Data Types | People API 성별·생년월일 응답 중 저장한 출생연도 | Product Personalization | 예 | 아니요 | Google 프로필 동의에 따른 선택 수집, 월·일은 앱 메모리에서 폐기, 제3자 공유 없음, Apple 유형 정의 최종 검토 |

현재 코드에서 위치, 연락처, 사진·영상, 오디오, 건강·운동, 금융·결제, 구매 이력의 수집 근거는
확인되지 않았다. 해당 권한·SDK·기능을 추가하면 `Not Collected` 판단을 즉시 재검토한다.

### 추적 신고 차단 항목

- iOS ATT 권한 요청 미구현
- 제3자 광고 SDK·미디에이션 어댑터와 별도 광고 소스는 없으나 AdMob 승인된 구매자의 데이터 처리 범위 확인 필요
- Google Mobile Ads의 IDFA 사용 조건 미충족, Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자는 처리 가능
- 현재 요청은 비맞춤형 또는 일반 요청이며 제한 광고와 Google 인증 CMP는 미구현
- 맞춤형 광고 동의 시 Google이 앱 데이터를 제3자 데이터와 결합하는 범위 미확정
- App Store Connect의 `Data Used to Track You`와 개인정보 보호 매니페스트 검증 미완료

현재 앱은 ATT를 요청하지 않아 IDFA 기반 앱·웹 간 추적 조건을 충족하지 않는다. 그러나 Google
Mobile Ads가 Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자와 광고 상호작용을 처리하고
광고 수요 사업자에게 일부 신호를 보낼 수 있으므로 Device ID, Product Interaction과 Advertising
Data의 수집·연결·공유를 신고 후보에서 제외하지 않는다. 추적 여부는 Apple의 추적 정의와 실제
SDK privacy report를 대조해 제출 직전에 확정한다.

## 4. Android 출시 결정 시 재검토 항목

Android는 출시 계획이 없으므로 Google Play Data Safety 신고 대상이 아니다. 아래 내용은
향후 Android 출시를 결정할 경우 SDK, 매니페스트, 광고 식별자 제어와 Google Play Data
Safety 신고를 당시 빌드와 최신 정책 기준으로 새로 검토한다. 현재 iOS 신고 내용에서 Android
구현을 추론하지 않는다.

## 5. 출시 차단 체크리스트

- [x] 개인 운영자 개인정보처리자·보호책임자와 문의 이메일 확정
- [x] 앱 생성 기기 ID 보존기간 확정
- [x] Google Sign-In·People API·Firebase·광고의 현재 데이터 흐름 기준 권장 분류 반영
- [x] Google 서비스별 실제 고정 국가는 비공개이며 공개 가능한 범위가 전 세계 Google·하위처리자 시설임을 확인
- [x] `전 세계` 표현만으로는 국내법상 국가명 고지 요건을 충족한다고 확정할 수 없음을 확인
- [ ] 구체 국가 또는 개인정보보호위원회 법령해석, 연락처·보유기간·법적 근거와 광고 승인된 구매자 범위 확보
- [x] 현재 출시에서는 ATT를 요청하지 않고 IDFA 기반 추적을 사용하지 않으며, 맞춤형 광고 미동의 시 비맞춤형 요청을 사용하는 것으로 확정
- [ ] iOS Privacy Manifest와 SDK privacy report 검토
- [ ] 선택 동의 전·철회 후 네트워크 요청 캡처로 광고·Crashlytics 동작 확인
- [ ] 처리방침 HTTPS URL과 앱 내 접근 경로 확인
- [ ] 스토어 제출 화면을 캡처하고 신고 검토일·빌드·SDK 버전 기록

## 6. 공식 참고 자료

- [Apple App Privacy Details](https://developer.apple.com/app-store/app-privacy-details/)
- [App Store Connect 앱 개인정보 관리](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy)
- [Google Mobile Ads iOS 데이터 공개](https://developers.google.com/admob/ios/privacy/data-disclosure)
- [Google Mobile Ads iOS 미디에이션](https://developers.google.com/admob/ios/mediation)
- [Firebase Privacy and Security](https://firebase.google.com/support/privacy/)

공식 문서가 바뀌거나 SDK가 업데이트되면 이 문서의 분류보다 최신 제공자 안내와 실제 빌드
동작을 우선한다.
