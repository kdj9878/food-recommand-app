# 스토어 데이터 신고 점검표

## 1. 사용 방법

이 문서는 2026-10-21 소스와 현재 의존성 잠금 파일 기준의 신고 후보이다. 스토어 콘솔에 그대로
복사하는 정답표가 아니다. Apple은 앱 자체 코드뿐 아니라 포함된 제3자 SDK의 처리를 함께
신고하도록 요구한다.

출시 빌드마다 다음 순서로 점검한다.

1. 제출할 iOS 빌드의 SDK 버전, Privacy Manifest와 콘솔 설정 확정
2. 앱 자체 서버·로컬 처리와 [데이터 인벤토리](data-inventory.md) 대조
3. Apple로 로그인, Google Sign-In, Google Mobile Ads와 Firebase의 최신 데이터 공개 문서 대조
4. 필수·선택 수집, 사용자 연결 여부, 광고 추적 여부를 플랫폼별로 판정
5. 처리방침 공개 URL과 앱 내 접근 경로 확인 후 스토어 초안 저장
6. 실제 네트워크 요청과 동의 철회 테스트 후 제출

## 2. 출시 플랫폼과 구현 범위

출시 대상은 iOS 15.0 이상의 iPhone 전용이다. Runner Xcode 프로젝트의 모든 빌드 구성은
`TARGETED_DEVICE_FAMILY = "1"`이며 iPad 전용 지원은 포함하지 않는다. Android는 출시 계획이 없으므로 현재
Google Play Data Safety 신고와 Android SDK 동작 검토 범위에서 제외한다.

| 항목 | iOS 구현 | 신고 영향 |
| --- | --- | --- |
| Google 로그인 | 포함 | 계정 식별자 신고 검토 |
| Apple 로그인 | 포함, 이름·이메일 scope 미요청 | Apple 개발자별 고유 식별자는 User ID로 신고. ID Token·authorization code·nonce는 인증 요청 후 미보관하고 refresh token은 암호화 저장 후 탈퇴 시 철회 |
| Google People API | 선택 동의 시 포함 | 성별·생년월일 응답을 선택 수집하고 월·일은 앱 메모리에서 폐기, 출생연도만 계정에 연결하여 저장, 제3자 공유·추적 없음 |
| Google Mobile Ads | 포함 | 비맞춤형 광고도 SDK 자동 수집·공유 항목 신고 필요 |
| 맞춤형 광고 선택 동의 | 포함 | 선택 수집 여부와 광고 목적 구분 |
| 광고 식별자 제어 | ATT 권한 요청·사용 설명 없음, release 빌드의 앱 직접 조회 없음. SDK의 앱·개발자 범위 식별자는 처리 가능 | IDFA 기반 추적은 현재 미사용, Device ID 수집·연결과 광고 사업자 공유는 신고 후보에 포함 |
| Firebase Crashlytics | 기본 비활성화, 선택 동의 시 수집, 미전송 보고서 삭제 구현 | 충돌·기기·설치·세션 식별 정보와 실제 수집 목적을 iOS App Privacy에 반영 |

## 3. App Store App Privacy 후보

Apple은 계정뿐 아니라 기기나 제3자 파트너가 식별할 수 있는 데이터도 `Linked to You`로
판정할 수 있다. 아래 `연결`과 `추적` 열은 앱 자체 처리와 현재 SDK Privacy Manifest를 합친
보수적 후보이다. SDK 선언은 SDK가 처리할 수 있는 범위이며 현재 설정에서 모든 항목이 실제로
전송된다는 증거는 아니므로 최종 빌드의 네트워크 동작과 함께 확인한다.

| Apple 데이터 유형 | 현재 처리 근거 | 목적 후보 | 연결 후보 | 추적 후보 | 필수·선택 및 확인사항 |
| --- | --- | --- | --- | --- | --- |
| Contact Info / Name·Email Address·Phone Number | GoogleSignIn SDK 선언 | App Functionality | SDK 선언상 예 | 아니요 | 앱 Backend에는 전송·저장하지 않음. Apple 로그인은 이름·이메일 scope를 요청하지 않음. 최종 통합 리포트와 실제 SDK 처리 대조 |
| Identifiers / User ID | 회원 UUID, Google·Apple 외부 ID | App Functionality | 예 | 아니요 | 계정·세션·동의 증명과 Apple token 철회. Apple refresh token은 계정 연결용 인증 정보로 암호화 저장되며 광고·분석에 사용하지 않음 |
| Identifiers / Device ID | 앱 생성 기기 ID, GoogleSignIn·광고 SDK 식별자 | App Functionality, Third-Party Advertising, Analytics | 예 | Google Mobile Ads 선언상 예 | 자체 ID는 비추적. 광고 SDK의 추적 선언과 실제 요청 설정을 분리 검토 |
| Location / Coarse Location | GoogleSignIn, Google Mobile Ads와 UMP SDK 선언 | App Functionality, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | 일부 SDK 선언상 예 | 아니요 | 앱에서 위치 권한·위치 API를 직접 사용하지 않음. SDK 실제 전송 확인 |
| Search History | 앱 내 검색어·조건 | Product Personalization, App Functionality | 예 | 아니요 | 이력 활용 동의 시에만 서버 저장 |
| Usage Data / Product Interaction | 좋아요, 음식 선택, 추천 노출·선택, 광고 상호작용 | App Functionality, Product Personalization, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | 예 | 아니요 | 앱 기능 이력과 광고 SDK 자료를 분리 검토 |
| Usage Data / Advertising Data | Google Mobile Ads SDK 선언 | Third-Party Advertising, Developer's Advertising or Marketing, Analytics | SDK 선언상 예 | 아니요 | 비맞춤형 광고에서도 실제 처리 확인 |
| Diagnostics / Crash Data | Crashlytics와 Google Mobile Ads SDK 선언 | App Functionality, Analytics | SDK 선언상 아니요 | 아니요 | 오류·진단 동의 시 Crashlytics 수집. 광고 SDK 처리는 별도 확인 |
| Diagnostics / Other Diagnostic Data | Crashlytics와 Google Mobile Ads SDK 선언 | App Functionality, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | SDK 선언상 아니요 | 아니요 | 오류·진단 동의와 무관한 광고 SDK 처리 여부 별도 확인 |
| Diagnostics / Performance Data | Google Mobile Ads와 UMP SDK 선언 | App Functionality, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | SDK 선언상 아니요 | 아니요 | 광고 SDK 실제 처리 확인 |
| Other Data / Other Data Types | People API 성별·생년월일 응답 중 저장한 출생연도 | Product Personalization | 예 | 아니요 | Google 프로필 동의에 따른 선택 수집, 월·일은 앱 메모리에서 폐기, 제3자 공유 없음, Apple 유형 정의 최종 검토 |

현재 앱 자체 코드에서 위치, 연락처, 사진·영상, 오디오, 건강·운동, 금융·결제, 구매 이력의
수집 근거는 확인되지 않았다. 다만 GoogleSignIn 등 SDK의 연락처·대략적 위치 선언은 위 후보에
포함한다. 해당 권한·SDK·기능을 추가하면 `Not Collected` 판단을 즉시 재검토한다.

Apple ID Token, authorization code와 nonce는 로그인 요청을 처리한 뒤 저장하지 않는다. Apple의
App Privacy 지침은 인증 token처럼 서버 호출 후 즉시 폐기되는 정보는 신고하지 않아도 된다고
설명한다. 반면 Apple 개발자별 고유 식별자는 회원 계정에 연결해 저장하므로 `User ID` 신고에
포함한다. Apple refresh token은 탈퇴 시 연결 해제를 위해 암호화 저장하지만 별도 광고·분석
프로필로 사용하지 않으며, 최종 App Store Connect 입력에서는 `User ID`의 계정 인증 목적에
포함되는지 당시 데이터 유형 도움말과 함께 다시 확인한다.

### Apple 로그인 제출 답변

| App Store Connect 질문 | 제출 후보 | 구현 근거 |
| --- | --- | --- |
| `Identifiers > User ID` 수집 | 예 | 내부 회원 UUID와 Google·Apple 외부 ID 저장 |
| 수집 목적 | `App Functionality` | 가입·로그인, 계정 보안, 세션과 탈퇴 시 Apple token 철회 |
| 사용자 연결 | 예 | 외부 ID와 회원 UUID로 계정에 연결 |
| 추적 사용 | 아니요 | 광고 SDK로 전달하거나 다른 회사 데이터와 결합하지 않음 |
| `Contact Info > Name / Email Address`의 Apple 로그인 직접 수집 | 아니요 | Apple credential 요청의 `scopes`가 빈 목록이며 Backend 요청·저장 필드에도 없음 |
| 일회성 인증 정보 별도 신고 | 아니요 후보 | ID Token·authorization code·nonce는 인증 처리 후 미보관. 최종 제출 시 Apple 예외 조건 재확인 |

### iOS Privacy Manifest 검토 결과

2026-10-21 codesign을 비활성화한 Release 기기 빌드에서 Apple 로그인 플러그인과 Runner의 앱
자체 매니페스트, SDK·플러그인 매니페스트 23개를 포함한 총 24개 `PrivacyInfo.xcprivacy`를
확인했다. SDK 매니페스트만으로 앱이 직접 수집하는 정보를 설명할 수 없으므로
`ios/Runner/PrivacyInfo.xcprivacy`를 Runner resource로 유지한다.

앱 자체 매니페스트에는 다음 내용을 선언한다.

- 추적 비사용과 빈 추적 도메인
- 계정·세션·동의 증명용 User ID
- 앱 생성 기기 ID
- 선택 동의에 따른 검색 이력
- 좋아요·추천 등 Product Interaction
- People API에서 저장하는 성별·출생연도에 해당하는 Other Data Types
- 모든 앱 직접 수집 항목의 사용자 연결과 비추적

현재 포함된 주요 SDK 매니페스트의 선언은 다음과 같다.

| SDK | 주요 데이터 선언 | Required Reason API 선언 |
| --- | --- | --- |
| Google Mobile Ads 13.3.0 | Device ID는 연결·추적, 대략적 위치·광고 데이터·Product Interaction은 연결, 진단 데이터는 비연결 | System Boot Time `35F9.1`, User Defaults `CA92.1`, Disk Space `E174.1` |
| User Messaging Platform | 대략적 위치·성능·Product Interaction 비연결·비추적 | User Defaults `CA92.1` |
| GoogleSignIn | 이름·이메일·전화번호·대략적 위치·User ID·Device ID·기타 데이터와 사용 정보 연결·비추적 | User Defaults `CA92.1` |
| sign_in_with_apple 8.2.0 | 설치된 iOS pod에 별도 Privacy Manifest 없음. 시스템 AuthenticationServices를 통해 이름·이메일 scope 없이 인증 요청 | 선언 없음 |
| FirebaseCrashlytics | Crash Data·Other Diagnostic Data 비연결·비추적 | User Defaults `CA92.1` |
| Flutter | 수집 데이터 선언 없음 | File Timestamp `0A2A.1`, `C617.1`, System Boot Time `35F9.1` |
| shared_preferences_foundation | 수집 데이터 선언 없음 | User Defaults `1C8F.1` |

앱 소유 네이티브 코드에서는 별도의 Required Reason API 사용을 확인하지 못해 Runner
매니페스트에 해당 선언을 중복하지 않았다. 각 SDK의 Required Reason API 사용 사유는 SDK
매니페스트가 담당한다.

2026-10-21 unsigned Release 앱 번들에서 `SignInWithApplePlugin` 포함과 위 매니페스트 구성을
검증했다. 설치된 `sign_in_with_apple` pod에는 별도 Privacy Manifest가 없고 Runner의 기존 User ID
선언이 Apple 외부 ID를 포함한다. 배포 서명된 제출 후보에서는 `Product > Archive` 후 Organizer의
privacy report를 생성해 위 표, 실제 네트워크 캡처와 App Store Connect 답변을 대조해야 한다.

### 추적 신고 차단 항목

- iOS ATT 권한 요청 미구현
- 제3자 광고 SDK·미디에이션 어댑터는 없으나 AdMob 계정에서 허용된 Google 인증 광고 소스에
  비맞춤형 RTB 요청의 user agent·축약 IP 주소 등이 전달될 수 있음
- Google Mobile Ads의 IDFA 사용 조건 미충족, Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자는 처리 가능
- 현재 요청은 비맞춤형 또는 일반 요청이며 제한 광고와 Google 인증 CMP는 미구현
- 맞춤형 광고 동의 시 Google이 앱 데이터를 제3자 데이터와 결합하는 범위 미확정
- Google Mobile Ads 매니페스트가 Device ID를 추적으로 선언하므로 App Store Connect의
  `Data Used to Track You` 제외 여부를 최종 통합 Privacy Report와 실제 광고 요청으로 확정 필요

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
- [x] Apple 로그인 요청 scope, 일회성 token 폐기, 외부 ID와 암호화 refresh token 저장 흐름 반영
- [x] Apple 외부 ID를 `User ID`, `App Functionality`, 사용자 연결, 비추적으로 분류
- [x] Google 서비스별 실제 고정 국가는 비공개이며 공개 가능한 범위가 전 세계 Google·하위처리자 시설임을 확인
- [x] 확인되지 않은 국가를 추정하지 않고 Google·해당 서비스 하위처리자 시설 운영 국가와 고정
  국가 미제공 사실을 함께 고지하는 운영 기준 확정
- [x] Google Sign-In·People API는 계정 연결·권한과 Google 정책 기준, Crashlytics는 90일 후
  제거 절차 시작, AdMob은 단일 최대기간 미공개와 보고서별 90일·2,555일 기준으로 보유기간 확정
- [x] 이전받는 자 법인명·공식 주소와 Google 제공 웹 문의 경로 확보
- [x] 광고 수신자를 Google Asia Pacific Pte. Ltd.와 요청 시점에 계정에서 허용된 Google 인증
  광고 소스로 확정하고 신규 광고 소스 자동 허용 해제
- [x] App Store에 제출할 개인정보 처리방침 대표 URL을 `https://meochuri.xyz/legal/privacy`로 확정
- [x] Apple 로그인을 반영한 `2026-11-21` 개인정보 처리방침 날짜 버전과 SHA-256 등록
- [x] 대표 URL `https://meochuri.xyz/legal/privacy` 외부 접근 확인 (2026-10-24 사용자 확인)
- [ ] 대표 URL의 게시 내용과 현재 적용 버전 원문 연결 확인
- [x] 현재 출시에서는 ATT를 요청하지 않고 IDFA 기반 추적을 사용하지 않으며, 맞춤형 광고 미동의 시 비맞춤형 요청을 사용하는 것으로 확정
- [x] 맞춤형 광고는 선택 동의로 제어하고 비맞춤형 광고에서 발생하는 Google의 기기 직접 처리는
  개인정보 처리방침에 별도 고지
- [x] Runner의 User ID 선언이 Google·Apple 계정 식별자를 모두 포함하는지 소스 기준 검토
- [x] Apple 로그인 포함 unsigned Release 앱에서 플러그인과 Privacy Manifest 24개 포함 재검토
- [ ] 배포 서명된 최종 archive에서 Xcode 통합 Privacy Report를 생성하고 App Store Connect 신고와 대조
- [ ] 선택 동의 전·철회 후 네트워크 요청 캡처로 광고·Crashlytics 동작 확인
- [x] 실기기 앱 내 개인정보 처리방침 접근 경로 확인 (2026-10-24 사용자 확인)
- [x] 실기기 앱 내 이용약관 접근 경로 확인 (2026-10-24 사용자 확인)
- [ ] 스토어 제출 화면을 캡처하고 신고 검토일·빌드·SDK 버전 기록

## 6. 공식 참고 자료

- [Apple App Privacy Details](https://developer.apple.com/app-store/app-privacy-details/)
- [App Store Connect 앱 개인정보 관리](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy)
- [Apple Privacy Manifest](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files)
- [Apple Required Reason API](https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api)
- [Apple 제3자 SDK 요건](https://developer.apple.com/support/third-party-SDK-requirements/)
- [Apple로 로그인 및 개인정보 보호](https://www.apple.com/kr/legal/privacy/data/ko/sign-in-with-apple/)
- [Apple 계정 삭제와 token 철회 TN3194](https://developer.apple.com/documentation/technotes/tn3194-handling-account-deletions-and-revoking-tokens-for-sign-in-with-apple)
- [Google Mobile Ads iOS 데이터 공개](https://developers.google.com/admob/ios/privacy/data-disclosure)
- [Google Mobile Ads iOS 미디에이션](https://developers.google.com/admob/ios/mediation)
- [Firebase Privacy and Security](https://firebase.google.com/support/privacy/)

공식 문서가 바뀌거나 SDK가 업데이트되면 이 문서의 분류보다 최신 제공자 안내와 실제 빌드
동작을 우선한다.
