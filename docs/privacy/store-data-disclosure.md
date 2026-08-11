# 스토어 데이터 신고 점검표

## 1. 사용 방법

이 문서는 2026-08-11 소스와 현재 의존성 기준의 신고 후보이다. 스토어 콘솔에 그대로
복사하는 정답표가 아니다. Apple과 Google은 앱 자체 코드뿐 아니라 포함된 제3자 SDK의
처리를 함께 신고하도록 요구한다.

출시 빌드마다 다음 순서로 점검한다.

1. 제출할 iOS·Android 빌드의 SDK 버전, 매니페스트와 콘솔 설정 확정
2. 앱 자체 서버·로컬 처리와 [데이터 인벤토리](data-inventory.md) 대조
3. Google Sign-In, Google Mobile Ads와 Firebase의 최신 데이터 공개 문서 대조
4. 필수·선택 수집, 사용자 연결 여부, 광고 추적 여부를 플랫폼별로 판정
5. 처리방침 공개 URL과 앱 내 접근 경로 확인 후 스토어 초안 저장
6. 실제 네트워크 요청과 동의 철회 테스트 후 제출

## 2. 플랫폼별 구현 차이

| 항목 | iOS | Android | 신고 영향 |
| --- | --- | --- | --- |
| Google 로그인 | 포함 | 포함 | 계정 정보와 식별자 신고 검토 |
| Google People API | 선택 동의 시 포함 | 선택 동의 시 포함 | 성별·출생연도를 선택 수집하고 계정에 연결, 제3자 공유·추적 없음 |
| Google Mobile Ads | 포함 | 포함 | 비맞춤형 광고도 SDK 자동 수집·공유 항목 신고 필요 |
| 맞춤형 광고 선택 동의 | 포함 | 포함 | 선택 수집 여부와 광고 목적 구분 |
| 광고 식별자 제어 | ATT 상태 조회만 구현, 권한 요청 없음 | 광고 ID 수집 제한 매니페스트 미확인 | 추적·광고 ID 신고를 제출 전 확정 |
| Firebase Crashlytics | 초기화·선택 동의 제어 구현 | 현재 Firebase 초기화 대상 아님 | iOS App Privacy에는 반영, Android Data Safety에는 현재 빌드 기준 제외 |

Android Data Safety는 배포 중인 버전·지역·연령대의 데이터 처리를 합산하는 단일 신고이다.
과거 활성 빌드에 Crashlytics가 포함됐다면 현재 코드에서 제외돼도 콘솔 범위를 다시 확인한다.

## 3. App Store App Privacy 후보

Apple은 계정뿐 아니라 기기나 제3자 파트너가 식별할 수 있는 데이터도 `Linked to You`로
판정할 수 있다. 아래 `연결`과 `추적` 열은 보수적 후보이며 실제 SDK 설정 확인 후 제출한다.

| Apple 데이터 유형 | 현재 처리 근거 | 목적 후보 | 연결 후보 | 추적 후보 | 필수·선택 및 확인사항 |
| --- | --- | --- | --- | --- | --- |
| Contact Info / Name | Google·앱 표시 이름 | App Functionality, Product Personalization | 예 | 아니요 | 계정 생성 시 수집, 표시 이름 수정 가능 |
| Contact Info / Email Address | Google 이메일 | App Functionality | 예 | 아니요 | 로그인 계정 식별에 사용 |
| Identifiers / User ID | 회원 UUID, Google 외부 ID | App Functionality | 예 | 아니요 | 계정·세션·동의 증명 |
| Identifiers / Device ID | 앱 생성 기기 ID, Firebase·광고 SDK 식별자 | App Functionality, Third-Party Advertising, Analytics | 예 후보 | 맞춤형 광고 시 예 후보 | 자체 ID와 SDK ID를 분리 검토 |
| Search History | 앱 내 검색어·조건 | Product Personalization, App Functionality | 예 | 아니요 | 이력 활용 동의 시에만 서버 저장 |
| Usage Data / Product Interaction | 좋아요, 음식 선택, 추천 노출·선택, 광고 상호작용 | App Functionality, Product Personalization, Third-Party Advertising, Analytics | 예 후보 | 광고 SDK 처리 시 예 후보 | 앱 기능 이력과 광고 SDK 자료를 분리 검토 |
| Usage Data / Advertising Data | 노출된 광고와 상호작용 | Third-Party Advertising | SDK 확인 | 맞춤형 광고 시 예 후보 | 비맞춤형 광고에서도 SDK 처리 확인 |
| Diagnostics / Crash Data | iOS Crashlytics 충돌 정보 | App Functionality | 기기 연결 후보 | 아니요 | 오류·진단 동의 시에만 수집 |
| Diagnostics / Performance Data | 광고 SDK 진단, Crashlytics 실행 정보 | App Functionality, Analytics, Third-Party Advertising | 기기 연결 후보 | SDK 확인 | SDK 최신 공개 문서 대조 |
| Other Data / Other Data Types | People API 성별·출생연도 | Product Personalization | 예 | 아니요 | Google 프로필 동의에 따른 선택 수집, 제3자 공유 없음, Apple 유형 정의 최종 검토 |

현재 코드에서 위치, 연락처, 사진·영상, 오디오, 건강·운동, 금융·결제, 구매 이력의 수집 근거는
확인되지 않았다. 해당 권한·SDK·기능을 추가하면 `Not Collected` 판단을 즉시 재검토한다.

### 추적 신고 차단 항목

- iOS ATT 권한 요청 미구현
- Google Mobile Ads가 실제 사용하는 IDFA와 제한된 광고 모드 설정 미확정
- 맞춤형 광고 동의 시 Google이 앱 데이터를 제3자 데이터와 결합하는 범위 미확정
- App Store Connect의 `Data Used to Track You`와 개인정보 보호 매니페스트 검증 미완료

맞춤형 광고를 출시하면 위 항목을 해소한 뒤 Apple 정의에 따라 관련 Device ID, Product
Interaction 또는 Advertising Data의 추적 여부를 `예`로 신고할 가능성이 높다. ATT 미허용
상태에서는 맞춤형 광고 요청을 보내지 않는 동작도 함께 검증한다.

## 4. Google Play Data Safety 후보

Google Mobile Ads 최신 Android 안내는 IP 주소, 사용자 상호작용, 진단 정보와 기기·계정
식별자를 광고·분석·부정행위 방지 목적으로 자동 수집·공유한다고 설명한다. 비맞춤형 요청만으로
이 항목이 모두 사라진다고 가정하지 않는다.

| Google Play 데이터 유형 | 현재 처리 근거 | 수집 | 공유 후보 | 목적 후보 | 필수·선택 및 확인사항 |
| --- | --- | --- | --- | --- | --- |
| Personal info / Name | Google·앱 표시 이름 | 예 | 서비스 제공자 예외 검토 | App functionality, Personalization | 계정 기능 |
| Personal info / Email address | Google 이메일 | 예 | 서비스 제공자 예외 검토 | Account management, App functionality | 계정 기능 |
| Personal info / User IDs | 회원 UUID, Google 외부 ID | 예 | 서비스 제공자 예외 검토 | Account management, App functionality, Security | 계정 기능 |
| Personal info / Other info | People API 성별·출생연도 | 예 | 아니요 | Personalization | Google 프로필 동의에 따른 선택 수집, 사용자 계정에 연결, 추적에 사용하지 않음 |
| App activity / In-app search history | 검색어·조건 | 예 | 아니요 후보 | Personalization, App functionality | 이력 활용 동의에 따른 선택 수집 |
| App activity / App interactions | 좋아요·선택·추천 노출, 광고 상호작용 | 예 | 광고 SDK는 예 | Personalization, App functionality, Advertising or marketing, Analytics | 앱 이력은 동의 상태에 따라 선택, 광고 SDK 자동 처리 별도 |
| App info and performance / Diagnostics | Google Mobile Ads 진단 | 예 | 예 | Advertising or marketing, Analytics, Fraud prevention | Android Crashlytics가 아닌 광고 SDK 기준 |
| Device or other IDs | 앱 생성 기기 ID, 광고 ID·app set ID 등 | 예 | 광고 SDK는 예 | Account management, Security, Advertising or marketing, Analytics, Fraud prevention | 앱 ID는 세션에 필수, 광고 식별자는 SDK 설정 확인 |
| Location / Approximate location | 광고 SDK가 IP 주소로 추정 가능한 위치 | 예 후보 | 예 후보 | Advertising or marketing, Analytics, Fraud prevention | SDK 최신 가이드와 콘솔 정의 재확인 |

People API로 수집한 성별·출생연도는 국내 서버에서 운영자가 직접 처리하며 제3자에게
공유하거나 추적에 사용하지 않는다. Google Sign-In·Firebase·광고의 데이터 처리는 별도이며,
각 서비스의 약관과 실제 목적을 검토하고 일괄적으로 `공유하지 않음`을 선택하지 않는다.

### Data Safety 공통 질문

| 질문 | 현재 후보 | 제출 전 증거 |
| --- | --- | --- |
| 전송 중 암호화 | 예 후보 | 운영 API·외부 SDK 전체 HTTPS와 예외 도메인 확인 |
| 데이터 삭제 요청 제공 | 예 후보 | 앱 내 회원 탈퇴 동선, 실제 서버 삭제와 tombstone 고지 확인 |
| 독립 보안 검토 | 아니요 후보 | 공인 심사 완료 증빙이 없으면 선택하지 않음 |
| 아동 대상 | 미확정 | 대상 연령과 Families 정책 적용 여부 확정 |
| 개인정보 처리방침 URL | 미확정 | HTTPS 공개 URL, 앱 내 동일 문서 접근 확인 |

회원 탈퇴 시 프로필 식별정보를 제거하지만 내부 회원 UUID와 탈퇴 상태·시각 tombstone은
남으므로 삭제 요청을 "모든 정보 즉시 삭제"로 설명하지 않는다. tombstone의 최종 삭제
시점을 처리방침에 먼저 확정한다.

## 5. 출시 차단 체크리스트

- [x] 개인 운영자 개인정보처리자·보호책임자와 문의 이메일 확정
- [ ] 프로필 tombstone, Refresh Token과 앱 생성 기기 ID 보존기간 확정
- [ ] Google Sign-In·Firebase·광고의 처리위탁·제3자 제공과 국외 이전 정보 확정
- [ ] iOS ATT 요청 여부와 맞춤형 광고 거부 시 동작 확정
- [ ] Android 광고 ID 수집 제한과 Limited Ads 설정 확정
- [ ] iOS Privacy Manifest와 SDK privacy report 검토
- [ ] Android App Bundle의 SDK Index 및 Data Safety 검토
- [ ] 선택 동의 전·철회 후 네트워크 요청 캡처로 광고·Crashlytics 동작 확인
- [ ] 처리방침 HTTPS URL과 앱 내 접근 경로 확인
- [ ] 스토어 제출 화면을 캡처하고 신고 검토일·빌드·SDK 버전 기록

## 6. 공식 참고 자료

- [Apple App Privacy Details](https://developer.apple.com/app-store/app-privacy-details/)
- [App Store Connect 앱 개인정보 관리](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy)
- [Google Play Data Safety 작성 안내](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Google Mobile Ads Android 데이터 공개](https://developers.google.com/admob/android/privacy/play-data-disclosure)
- [Firebase Privacy and Security](https://firebase.google.com/support/privacy/)

공식 문서가 바뀌거나 SDK가 업데이트되면 이 문서의 분류보다 최신 제공자 안내와 실제 빌드
동작을 우선한다.
