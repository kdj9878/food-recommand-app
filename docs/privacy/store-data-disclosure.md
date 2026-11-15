# 스토어 데이터 신고 점검표

## 1. 사용 방법

이 문서는 2026-10-21 소스와 현재 의존성 잠금 파일 기준의 신고 후보이다. 스토어 콘솔에 그대로
복사하는 정답표가 아니다. Apple은 앱 자체 코드뿐 아니라 포함된 제3자 SDK의 처리를 함께
신고하도록 요구한다.

2026-10-27 후속 확인: Google Mobile Ads SDK / Sellside Support가 SDK 13.3.0·ATT 미승인·
Publisher first-party ID 활성화·공통 계정 ID 미전달 구성에서 Device ID 추적 `No` 신고 가능하다고
답변했다. 기존 미확정 사유는 제공자 답변 확보로 해소하며, 현재 구성의 `No` 유지 근거로 기록한다.
수집·연결·목적 신고는 유지하고 SDK 매니페스트는 변경하지 않는다. 같은 날 사용자 요청과
최종 정확성·준수 약정 동의 확인 후 App Privacy Publish를 완료했다. 최종 출시 빌드 대조와
앱 버전 심사 제출은 별도 단계다.
[지원 답변과 심사 Notes 문구](https://app.notion.com/p/41902e5184fb8142b1e8d48f3b754088) 참조.

지원 회신은 해당 SDK 버전·ATT·식별자·광고 소스 구성에 한정한다. SDK·ATT·광고 소스·계정 식별자 전달을 변경하면 재검토하며,
추적 `No`를 식별자 미수집·익명 처리로 해석하지 않는다. SDK의 `PrivacyInfo.xcprivacy`와 서명은 수정하지 않는다.
Crashlytics의 철회는 새 전송 결정 차단과 SDK 보관 보고서 폐기 범위이며 GoogleDataTransport에 이미 인계된 보고서의 업로드·재시도 취소를 보장하지 않는다.
Flutter의 전송 Future 완료도 서버 수신 완료를 뜻하지 않는다. 자동 수집은 상시 비활성화하고 서버 동의 복원 뒤 실행당 한 번 적격 보고서의 전송·삭제를 결정한다.
저장된 자동 수집 override가 있는 기존 설치의 첫 전환 실행과 이후 비활성화 실행을 구분한다.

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
| Identifiers / Device ID | 앱 생성 기기 ID, GoogleSignIn·광고 SDK 식별자 | App Functionality, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | 예 | 아니요 (현재 구성의 지원 답변 근거) | 2026-10-27 SDK 지원 회신 확인. 정적 매니페스트는 보존하고 최종 빌드와 심사 Notes 대조 |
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

### 추적 신고 재검토 항목

- iOS ATT 권한 요청 미구현
- 제3자 광고 SDK·미디에이션 어댑터는 없으나 AdMob 계정에서 허용된 Google 인증 광고 소스에
  비맞춤형 RTB 요청의 user agent·축약 IP 주소 등이 전달될 수 있음
- Google Mobile Ads의 IDFA 사용 조건 미충족, Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자는 처리 가능
- 현재 요청은 비맞춤형 또는 일반 요청이며 제한 광고와 Google 인증 CMP는 미구현
- 맞춤형 광고 자체 동의와 ATT 승인은 별개. 현재 구성의 타사 데이터 결합·추적 No 신고에 관한
  Google SDK 지원 답변을 2026-10-27 확보했으며 이후 설정 변경 시 재검토
- Google Mobile Ads 매니페스트의 Device ID 추적 선언은 그대로 유지. 최종 통합 Privacy Report의
  정적 선언과 실제 신고의 차이는 지원 답변을 근거로 App Review Notes에 설명

현재 앱은 ATT를 요청하지 않아 IDFA 기반 앱·웹 간 추적 조건을 충족하지 않는다. 그러나 Google
Mobile Ads가 Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자와 광고 상호작용을 처리하고
광고 수요 사업자에게 일부 신호를 보낼 수 있으므로 Device ID, Product Interaction과 Advertising
Data의 수집·연결·공유를 신고 후보에서 제외하지 않는다. 추적 여부는 Apple의 추적 정의와 실제
SDK privacy report를 대조해 제출 직전에 확정한다.

### 2026-10-25 Device ID 신고 판단과 저장 결과

App Store Connect에서 선택된 iOS `1.0.0` 빌드 `5`에 대해 Device ID 수집을 신고하고,
사용자 연결은 `Yes`, 추적 사용은 `No`로 저장했다. 이용 목적은 `App Functionality`,
`Analytics`, `Third-Party Advertising`, `Developer's Advertising or Marketing`이다.
이 목적 목록은 자체 인증 세션 처리와 포함된 SDK의 선언을 합친 범위다.
App Privacy 전체 `Publish`는 실행하지 않았다.

후속 상태 (2026-10-27): 사용자 요청으로 14개 데이터 유형과 Device ID 목적 4개·연결 Yes·
추적 No를 UI에서 확인했다. 최종 공개 약정에 대한 사용자 동의를 받은 뒤 Publish를 실행했고
`Published a few seconds ago` 표시를 확인했다. 미리보기는 Contact Info, Usage Data,
Identifiers, Search History, Location, Other Data를 연결 데이터로, Diagnostics를 비연결 데이터로
표시하며 추적 데이터 영역은 없다. 개인정보 처리방침 URL은 `https://meochuri.xyz/legal/privacy`다.
이 작업은 App Privacy 응답 공개이며 앱 버전의 Add for Review·심사 제출·출시가 아니다.
Distribution은 여전히 1.0.0 Prepare for Submission이며 이 작업에서 선택 빌드를 변경하지 않았다.

판단에 사용한 증거는 다음과 같다.

- 로컬의 2026-10-25 배포용 Archive에서 Bundle ID `xyz.meochuri.app`, 버전 `1.0.0`,
  빌드 `5`, iPhone 기기군과 Privacy Manifest 24개 확인
- 해당 Archive의 앱 자체 Device ID는 기능용·사용자 연결·비추적, GoogleSignIn은
  분석용·사용자 연결·비추적으로 선언
- Google 광고 SDK는 Device ID를 광고·분석용·사용자 연결·추적으로 선언하며, 이 범용
  선언 자체를 현재 앱에서 모든 추적 기능이 활성화됐다는 증거로 해석하지 않음
- 빌드에 `NSUserTrackingUsageDescription`이 없고 소스에 ATT 승인 요청 경로가 없음
- 자체 기기 ID는 앱 설치 단위 인증 세션용이며, 회원 식별자를 광고 요청에 전달하는
  별도 경로나 추가 미디에이션·어트리뷰션 SDK 연동은 확인되지 않음
- AdMob 게시자 데이터에서 퍼스트 파티 ID `on`, 앱 애널리틱스 연결·사용자 통계 설문조사
  `off` 확인. 비활성화 확인창은 취소했으며 연결 데이터를 삭제하지 않음
- Google은 Publisher first-party ID가 게시자의 앱 범위에서 사용되며 다른 회사 앱의 활동과
  연결하는 데 사용할 수 없다고 설명. IDFV 등의 입찰 수요 공유 가능성은 별도로 고지
- Apple의 추적 정의는 다른 회사의 데이터와 결합하는 광고·광고 측정 또는 데이터 브로커
  공유이며, 동일 제공자 앱 범위 분석이나 기기 내 비식별 처리와 구분

최초에는 현재 코드·콘솔 설정이 제공자의 공개된 범위대로 동작한다는 전제에서 비추적으로
분류했으나, 이 추론만으로 SDK 전체의 비추적을 확정할 수 없어 미확정 초안으로 정정했다.
광고 사업자에게 데이터가 전혀 전달되지 않는다는 의미가 아니며,
`ATT 미요청 = 비추적` 또는 `퍼스트 파티 ID 활성화 = 추적`이라는 단순 등식도 사용하지 않는다.
당시에는 SDK 범용 선언과 실제 구성 사이의 차이를 미해소 항목으로 유지했다.
2026-10-27 제공자 회신으로 현재 구성의 추적 No 신고 근거를 확보했으며, SDK 정적 선언은 보존한다.

검증 한계: 광고 철회 후 NPA 요청과 개발용 Crashlytics 동의 흐름은 아래 범위에서 관찰했으나,
최초 미동의·배포 빌드 전체 및 Google·구매자의 서버 내부 처리는 검증 완료 상태가 아니다.
최초 판단은 Archive 매니페스트 직접 검사였으며, 이후 아래와 같이
Xcode Organizer 통합 Privacy Report 생성·대조를 완료했다.
ATT·IDFA, 광고 SDK·어댑터, 식별자 전달, 광고 구매자 데이터 사용 또는 AdMob 설정이 바뀌면
답변을 다시 검토한다. 실제로 Apple 정의의 추적이 확인되면 비추적 답변을 유지하지 않고
추적 전 ATT 승인과 거부 시 비추적 동작을 포함해 구현 및 신고 내용을 함께 수정한다.

#### 공식 자료 재조사 결과

2026-10-25 Google 공식 개발 문서·도움말·공개 SDK 지원 답변을 재조사했다.
SDK 13.3.0의 해당 조합에 대해 App Store Connect의 추적 질문에 `No`로 답할 수 있다는
Google SDK 팀의 명시적 답변은 확인하지 못했다. 추적을 한다는 확정 증거와도 구분한다.

- [First-party identifiers and data](https://support.google.com/admob/answer/14199649?hl=en):
  Publisher first-party ID는 게시자 앱 범위이며 다른 회사 앱 활동 연결에 사용 불가.
  동시에 구매자의 기기 내 비식별 처리와 IDFV 등 식별자의 입찰 수요 공유 가능성도 설명.
  이 식별자 설명을 SDK·Google·모든 구매자 처리 전체의 비추적 보장으로 확대하지 않음
- [iOS Privacy strategies](https://developers.google.com/admob/ios/privacy/strategies):
  ATT는 IDFA 접근을 위한 승인 경로이며 Publisher first-party ID는 기본 활성화.
  퍼스트 파티 개인화 자체를 Apple 정의의 추적과 동일시하지 않음
- [App store data disclosure](https://developers.google.com/admob/ios/privacy/data-disclosure):
  광고·분석용 앱·개발자 범위 기기 식별자를 포함한 수집과 개발자의 신고 검토 책임 설명.
  해당 구성에 대한 추적 신고 `No` 예외는 명시하지 않음
- [13.3.0 릴리스 노트](https://developers.google.com/admob/ios/rel-notes):
  연령 제한 API, 광고 사전 로드 헤더, Open Measurement 변경 기록.
  ATT 미승인 상태의 데이터 결합 범위를 보장하는 문구는 확인되지 않음

Google SDK 지원에 확인할 구성은 한국 배포, SDK 13.3.0, ATT 미요청,
Publisher first-party ID 활성화, 추가 미디에이션 SDK 없음, 앱 자체 회원 ID 미전달이다.
광고 요청은 항상 NPA가 아니라 앱의 선택 동의 전·거부·철회 시 NPA, 동의 시 일반 요청이라는
두 경로를 모두 명시해야 한다. 각 경로와 ATT `notDetermined`·`denied`·`restricted`에서
Google 및 허용된 입찰 구매자가 다른 회사 데이터와 결합해 광고·광고 측정을 하는지,
Device ID `No` 신고 가능 여부와 필요한 추가 제한 설정을 확인한다.
2026-10-25 [Google Mobile Ads SDK 공식 지원 양식](https://support.google.com/admob/contact/contact_us_gma_sdk?hl=en)으로
문의 전송 완료. 접수 화면의 `Your email has been sent`와 지원팀 메시지 수신 안내 확인.
제목은 `iOS SDK 13.3.0: Device ID tracking disclosure with no ATT and Publisher first-party ID enabled`이며,
빌드 5의 Xcode 통합 Privacy Report PDF를 첨부했다. SDK 구성, NPA·일반 요청 양쪽의 데이터
결합 범위, ATT 상태별 추적 여부, Device ID `No` 신고 가능 여부와 필요한 제한 설정,
목적별 처리 및 추후 ATT 도입 시 초기화 순서를 질문했다.
당시에는 개별 확인 답변 전이라 미확정으로 유지했다. 2026-10-27 사용자 제공
Sellside Support 회신으로 현재 구성의 Device ID 추적 No 신고 근거를 확보했다.
공식 문서와 회신의 적용 범위를 구분한 [후속 기록](https://app.notion.com/p/41902e5184fb8142b1e8d48f3b754088) 참조.

판단 근거:

- [Google First-party identifiers and data](https://support.google.com/admob/answer/14199649?hl=en)
- [Google Privacy strategies for iOS](https://support.google.com/admob/answer/9997589)
- [Google Authorized Buyers Program Guidelines](https://www.google.com/intl/en/authorizedbuyers/guidelines/)
- [Apple User Privacy and Data Use](https://developer.apple.com/app-store/user-privacy-and-data-use/)
- [Apple App Privacy Details](https://developer.apple.com/app-store/app-privacy-details/)

### 2026-10-25 Xcode 통합 Privacy Report 대조

Xcode Organizer의 `Archives`에서 `2026-10-25 09:07` 생성된 `1.0.0 (5)`를 선택하고
`Generate Privacy Report`로 PDF를 내보냈다. Organizer에서 해당 Archive의
`Uploaded to Apple` 상태와 업로드 빌드 번호 `5`를 확인했다.
보고서 파일명은 `Meochuri-Build5-PrivacyReport.pdf`, SHA-256은
`a7d02722058eaf9f9d91c80d66ce8ce54ee2e7e9587ded1046727c4c3c7c131c`이다.

| 대조 항목 | 결과 |
| --- | --- |
| 수집 유형 | 통합 보고서의 14개 유형 모두 App Store Connect 저장 항목에 포함 |
| 사용자 연결 | 연락처·위치·검색·식별자·사용 정보·기타 데이터는 연결, 진단 3개 유형은 비연결로 일치. SDK별 비연결 선언과 연결 선언이 함께 있으면 연결 범위를 포함 |
| 이용 목적 | SDK·앱 매니페스트의 목적 합집합을 신고 범위에 포함. User ID의 개인화 목적은 계정에 연결된 서비스 개인화 처리를 추가 반영한 범위 |
| 추적 | Google 광고 SDK의 Device ID만 `YES`. 앱 자체·GoogleSignIn Device ID와 나머지 유형은 `NO`. 현재 신고의 Device ID `No`와 차이가 있으며 위 설정·제공자 문서 기반 판단 및 검증 한계 적용 |

보고서는 매니페스트 선언을 집계한 자료로 실제 요청이나 제공자의 서버 내 데이터 결합을
검사한 결과가 아니다. 생성·대조 완료가 Device ID 비추적 동작의 실증이나 App Privacy
공개 완료를 의미하지 않는다. 이 작업에서 App Store Connect 답변과 AdMob 설정은 변경하지 않았다.

### 2026-10-25 실기기 동의 검증 결과와 Crashlytics 출시 차단 항목

동의 조회 실패 재현 시 Flutter의 Backend `HttpClient`는 iPhone Wi-Fi 프록시를 자동 적용하지
않으므로 개발·프로파일에서 `API_PROXY`를 지정해야 한다. VS Code의
`Flutter Crashlytics Test - Device (Charles)` 구성으로 로컬 HTTP Backend 요청을 Charles에
보낸 뒤 `/api/me/privacy/optional-consents`만 차단한다. 광고·Crashlytics SDK는 기존 Wi-Fi
프록시 설정으로 관찰하고 보고서 호스트는 차단하지 않는다. 릴리스에서는 `API_PROXY` 무시.
설정·주의 사항은 루트 README의 실기기 실행 절차 참고. API 차단 기록이 없는 기존 캡처는
동의 조회 실패 검증 통과 근거로 사용하지 않는다.

광고 교체 검증 로그: 개발·프로파일 실행의 Flutter 콘솔에서 `[AdLifecycle]`로 필터링한다.
릴리스에서는 이 로그를 출력하지 않는다. 앱 실행 내 요청 순번 `#번호`, 동의 변경 세대
`revision`, 요청 시점의 `npa`와 UTC 시각만 기록하며 사용자·기기 식별자와 응답 원문은 제외한다.
`npa=0`은 앱이 비개인화 요청을 지정하지 않았다는 뜻이며 실제 맞춤형 광고나 ATT 승인 의미는 아니다.

- 준비된 광고: 기존 번호의 `loaded` 후 철회 시 `dispose_requested reason=consent_changed`,
  새 `npa=1` 번호의 `loaded` → `show_requested` → `shown` 및 `impression` 확인.
- 로딩 중 광고: Response Breakpoint에서 새 `npa=1` 응답을 먼저 Execute하고 기존 응답을
  나중에 Execute. 기존 번호의 `loaded` → `dispose_requested reason=stale_response`,
  새 번호의 `shown` 및 `impression` 확인. 기존 번호에는 `show_requested`·`shown`이 없어야 한다.
- 배너는 실제 SDK 노출 콜백인 `impression`으로 확인. 전면 광고의 `show_requested`는 표시 호출,
  `shown`은 SDK 전체 화면 표시 콜백이다. `dispose_requested`는 앱이 SDK 폐기를 호출한 기록이며
  네이티브 리소스 해제 완료나 이미 시작된 네트워크 전송 취소를 보장하지 않는다.
- Breakpoint가 오래 걸려 `load_failed`가 발생하면 늦은 성공 응답 폐기 검증으로 간주하지 않는다.
  로그 수집은 Charles 테스트 중 Flutter 실행 연결을 유지한 상태로 수행한다.

사용자 제공 Charles 캡처·Firebase 이벤트 화면 및 수행 확인 기준의 결과다.
시각은 Asia/Seoul 기준이며 개발 테스트 빌드의 버전 표시가 `1.0.0 (5)`여도
App Store용 Archive와 동일한 실행 환경으로 간주하지 않는다.

| 시나리오 | 결과와 검증 범위 |
| --- | --- |
| 운영 앱 광고 동의 철회·재실행·상세 배너 | 캡처된 전면 광고와 `320x50_mb` 배너 요청에 `npa=1`, HTTP 200 확인. Google 서버 내부 처리의 증명은 아님 |
| 게스트 광고 NPA | 2026-10-25 사용자 제공 개발 앱 요청 이력에서 `interstitial_mb` 전면 광고 2건과 `320x50_mb` 배너 1건 모두 `npa=1`, HTTP 200·Complete 확인. 앞선 미관찰은 사용자 확인상 iPhone 프록시 비활성화 때문. 최초 설치 상태·운영 배포 빌드까지 검증한 것으로 확대하지 않음 |
| 로그인·광고 동의 후 요청 전환 | 같은 날 사용자 제공 개발 앱 이력에서 `320x50_mb` 배너 2건·`interstitial_mb` 전면 광고 1건 모두 URL에 `npa` 없음, HTTP 200·Complete 확인. 게스트 이력의 `npa=1`과 비교해 명시적 NPA 신호 제거 확인. 실제 맞춤형 광고 제공·모든 개인정보 제한 해제·ATT 승인·비추적 여부의 증명은 아님 |
| 전면 광고의 늦은 응답 폐기 | 개발·프로파일 로그에서 20:59:59 기존 `#1 npa=0` 요청, 21:00:10 철회 후 `#2 npa=1` 요청, 21:00:25 새 응답 완료, 21:00:28 기존 응답 완료 직후 `dispose_requested reason=stale_response`, 21:00:33 새 광고 `#2`의 `shown`·`impression` 확인. 기존 요청 취소·네이티브 해제 완료의 증명은 아님 |
| 7번 준비된 전면 광고의 철회 시 폐기 | 2026-10-26 사용자가 `Flutter Crashlytics Test - Device` 프로파일 빌드에서 안내된 모든 통과 기준 확인. 철회 전 기존 광고의 `loaded`, 철회 시 같은 번호의 `dispose_requested reason=consent_changed`, 새 `npa=1` 광고의 로드·표시·노출 및 기존 번호의 표시 요청·표시 없음 확인으로 기록. 개별 시각·추가 로그 캡처는 미제공. 앞서 확인한 늦은 응답 폐기와 함께 안내한 7번 전면 광고 시나리오 완료이며 운영 Release 광고·네이티브 해제 완료·전송 취소까지 확대하지 않음 |
| 내부 TestFlight의 운영 Firebase 정상 수신 | 2026-10-26 사용자가 내부 TestFlight 배포·Crashlytics 메뉴 노출에 이어 운영 Firebase 보고서 수신을 확인. 내부 Release의 정상 전송 경로 확인이며 빌드 번호·충돌 시각·표식 캡처는 미제공. 기존 자동 모드 보고서 전환·운영 철회 검증 통과로 확대하지 않음 |
| 내부 TestFlight의 동의 철회 후 미전송 | 2026-10-26 사용자가 같은 내부 TestFlight 빌드에서 동의 철회 후 충돌·재실행 시 보고서 미수신을 확인. 내부 Release의 철회 경로 확인이며 개별 충돌 시각·관찰 기간·캡처는 미제공. 기존 큐 취소·자동 모드 전환·최종 출시 빌드 검증과 구분 |
| 3번 로그아웃·계정 전환 | 2026-10-26 사용자가 안내한 로그아웃·게스트 재실행 관찰 및 동의 ON인 A에서 로그아웃 후 동의 OFF인 B로 로그인·테스트 충돌·재실행 순서를 진행하고 운영 Firebase 보고서 미수신을 확인했다고 보고. 이 시나리오는 사용자 확인 완료. 서버 동의 삭제를 뜻하지 않으며, 게스트의 새 충돌 생성·이전 계정의 미전송 보고서 전환·GDT 큐 취소까지 검증한 것으로 확대하지 않음. 개별 시각·관찰 기간·캡처는 미제공 |
| 수동 모드에서 동의 조회 실패 시 보고서 전송 보류 | `API_PROXY`를 추가한 뒤 사용자가 안내된 모든 통과 기준에 문제가 없음을 확인 (2026-10-25). 동의 API 차단·실패, 실패 중 보고서 업로드 미관찰·Firebase 미수신 및 차단 해제 후 새 충돌 수신을 수행 확인으로 기록. 이번 확인의 개별 시각·추가 캡처는 미제공. 기존 자동 전송 큐 취소·운영 배포 빌드 검증으로 확대하지 않음 |
| 개발 Crashlytics 동의 후 충돌 | 16:33:17 테스트 충돌 이벤트 수신 확인 |
| 철회 중 충돌·재동의 | 16:39 충돌은 재실행 후 16:45까지 미수신, 재동의·재실행 후에도 미수신 유지. 이후 새 충돌 수신으로 수집 재개 확인 |
| 최초 미동의 및 철회 직후 시나리오 | 사용자가 검증 순서의 2번까지 확인했다고 보고. 개별 시각과 추가 캡처는 미기록 |
| 오프라인 충돌 → 업로드 차단 → 동의 철회 → 차단 해제·재실행 | **실패**. 17:07:12 보고서 연결 차단, 17:07:51 재연결. 동일 충돌이 Firebase에 뒤늦게 수신됐다고 사용자 확인. 차단 해제 전에 철회 저장 완료, 이후 계속 미동의 상태였다고 명시적 확인 |

위 실패를 재현한 당시의 `CrashDiagnosticsConsentController.apply(false)`는 수집 비활성화 후
`deleteUnsentReports()`를 호출한다. 설치된 FirebaseCrashlytics SDK의
`FIRCLSReportManager.m`은 시작 시 자동 수집이 켜진 경로에서 보고서 업로드를 시작하며
send/delete 요청을 존중하지 않는다고 명시한다. `FIRCLSReportUploader.m`은 보고서를
GoogleDataTransport에 전달한 뒤 원래 보고서를 정리하는 경로를 포함한다.
실제 대기열 파일을 직접 검사한 것은 아니지만 관찰된 재전송을 설명하는 코드 근거다.

Firebase 공개 API 문서에서도 수집 비활성화는 다음 실행 적용이며,
`deleteUnsentReports()`는 자동 수집 비활성화 상태의 미전송 보고서에만 적용된다고 명시한다.
이미 전송 처리에 들어간 요청·GoogleDataTransport 대기열을 취소하는 API로 해석하지 않는다.
현재 테스트의 fake는 Dart 호출 순서만 검증하며 이 네이티브 전송·재시도 동작을 검증하지 못한다.

2026-10-26 지원 답변에서 이 재전송은 GDT 인계 이후의 취소 불가 제약으로 확인됐다.
따라서 기존 큐 취소를 미확인 API로 해결할 문제로 남겨두지 않되, 철회 시 전송 중지까지
보장한다고 표시하지 않는다. 지원 범위와 앱이 보장하는 철회 시점을 정리하고 구현·정책·
실기기 회귀 검증을 함께 검토한다. 게시된 정책 원문은 이번 답변 기록에서 변경하지 않았다.

- [Firebase Crashlytics iOS API](https://firebase.google.com/docs/reference/ios/firebasecrashlytics/api/reference/Classes/FIRCrashlytics)

### 2026-10-25 수동 전송 개선 코드와 재검증 범위

`CrashDiagnosticsConsentController`를 별도 서비스로 분리했다. 앱은 자동 수집을 활성화하지 않고
초기화 시 SDK override를 `false`로 저장한다. handler 연결 직후의 임시 미동의로 보고서를
지우지 않으며, 서버 동의 조회 완료 또는 게스트 확정 후에 실행당 한 번만 SDK 보고서를 조회한다.
이전 실행의 적격 마커와 현재 동의가 모두 참일 때만 `sendUnsentReports()`를 호출하고,
그 외의 이전 보고서는 `deleteUnsentReports()`로 폐기한다. 조회·저장 실패는 전송 차단으로 처리한다.

마커는 사용자 식별자가 없는 로컬 boolean이다. 초기화 즉시 기본 미적격으로 저장하므로 동의
복원 실패·중도 종료는 다음 전송 대상에서 제외된다. 미동의·게스트·철회·로그아웃을 한 번이라도
거친 실행은 재동의해도 적격으로 되돌리지 않는다. 따라서 첫 동의·재동의 후 앱을 재실행한 뒤
새 충돌을 발생시키고 다시 실행해야 수신 정상 경로를 확인할 수 있다. 일부 진단 자료 유실을
감수하고 미동의 기간 자료의 사후 전송을 차단하는 보수적 설계다.

보고서 조회·동의 변경을 직렬화하고 조회 대기 중의 철회가 오래된 동의로 전송되지 않도록 한다.
SDK가 실행당 한 번 처리하는 send/delete 결정을 반복하지 않으며 전송·삭제 실패 실행은
미적격으로 유지한다. 이전 SDK 경계 fake 테스트와 달리 전송·폐기·실패·경합·실행 간 마커를 검증한다.

이 변경은 기존 전송 큐를 회수하지 않는다. 기존 설치의 저장된 자동 수집 `true`가 첫 Firebase
초기화에 적용되는 위험도 남아 있다. 공개 API로 `false`를 저장해 후속 실행을 수동 모드로 전환하되,
첫 전환 실행의 자동 전송을 막았다고 표시하지 않는다. 게시된 정책 원문은 변경하지 않았으며,
전송 취소·삭제 보장 표현의 개정 필요 여부는 별도 검토 대상이다. Firebase 지원 답변은 아래에 반영했다.

실기기 재검증:

- 수동 모드 변경 후 사용자가 `동의 저장 → 종료·홈 화면 재실행 및 로그인 복원 → 강제 충돌 →
  재실행` 순서로 시험했고 Firebase 보고서 수신을 확인했다고 보고했다 (2026-10-25).
  최초 미수신 보고는 이후 수신 확인으로 정정했다. 개별 이벤트 시각·새 캡처는 미기록이며,
  이 확인은 정상 전송 경로에 한정한다.
- 이후 사용자가 새 수동 모드에서 미동의·철회 후 보고서가 전송되지 않음을 확인했다고 보고했다
  (2026-10-25). 해당 경로는 사용자 실기기 확인 완료로 기록한다. 개별 충돌 시각·관찰 기간·
  추가 캡처는 미기록이며, 조회 실패·계정 전환·기존 큐 취소·운영 배포 빌드까지 확대하지 않는다.
- 이후 `API_PROXY`를 사용한 동의 조회 실패 검증의 모든 통과 기준을 사용자가 확인했다
  (2026-10-25). 조회 실패 중 전송 보류와 차단 해제 후 새 충돌 수신은 위 표에 별도로 기록한다.
  실패 전에 생성된 보고서의 사후 전송을 요구하거나 기존 전송 큐 취소가 해결됐다고 해석하지 않는다.

1. 새 설치 및 이전 자동 모드 설치를 구분해 시작 시 자동 수집 설정·동의 복원 전 전송 여부 확인
2. 첫 동의 후 재실행 → 새 충돌 → 재실행으로 적격 보고서 수신 확인
3. 미동의·조회 실패·로그아웃·계정 변경 실행의 보고서가 재동의 후에도 전송되지 않는지 확인
4. 보고서 조회 대기 중 철회·수동 전송 시작 전 철회 시 전송 차단 확인
5. 수동 전송 후 네트워크 차단 → 철회 → 재시도는 GDT 인계 이후 취소 불가인 SDK 제약으로 기록

8번 기존 자동 수집 설치의 전환 검증은 **첫 일반 출시의 필수 항목에서 해당 없음**으로 정리한다
(2026-10-27). 사용자 확인상 첫 출시부터 자동 수집 false를 사용하고 자동 수집 true 버전을
일반 사용자에게 배포한 이력이 없다는 전제다. 이전 자동 모드 빌드를 사용한 내부 테스트 설치는
일반 신규 설치와 구분하며 SDK의 첫 전환 실행 제약은 주의사항으로 보존한다.
이는 전환 테스트 통과나 취소 한계 해소가 아니라 출시 대상에 해당 상태가 없다는 판정이다.
기존 상태를 보존해야 하는 내부 테스터는 false 저장 이후 후속 실행을 구분해 확인한다.
운영 Bundle ID의 정상 수신·철회 미수신은 별도 내부 TestFlight 검증 결과로 유지한다.
[내부 TestFlight 충돌 검증](internal-testflight-crash-verification.md) 참조.

9번 최종 출시 빌드 확인은 [최종 출시 점검 순서](release-verification-checklist.md)에 따라
테스트 옵션을 끈 새 Archive·출시 가능한 배포·정상 기능·공개 문서·신고를 대조한다.
App Privacy 공개 완료와 내부 테스트 통과를 최종 출시 빌드 확인 완료로 대신하지 않는다.

4번의 `checkForUnsentReports()` 대기 중 철회는 제어기 테스트에서 조회 결과를 보류한 뒤
`apply(false)`를 먼저 적용하는 방식으로 검증한다. 전송 0회·삭제 1회·실행 적격 false를
단언하며 전체 Flutter 테스트에서 통과했다. 현재 초기화 완료 전에는 설정 화면 접근이
불가능하므로 Charles 실기기 조작으로 이 경합을 재현했다고 기록하지 않는다.
자동 테스트 통과와 네이티브 SDK 실기기 경합 미검증을 구분한다 (2026-10-26).

Firebase 공식 문의 양식에 SDK 버전·재현 단계와 전송 큐 취소·기존 설치 전환·공개 API 범위를
작성했고, 사용자가 수동으로 문의를 전송한 뒤 아래 기술 답변을 제공했다.

지원 문의 상태: **Case 10434129 담당자 기술 답변 확인** (2026-10-26).
첨부된 Firebase 자동 접수 이메일 PDF에서 사례 번호와 문의 수신 확인을 확인했다.
이전 자동 제출 세 차례는 서버 오류로 실패했으며 개발 프로젝트 선택·본문 축약 후에도 동일했다.
[작성한 문의 본문과 상태](https://app.notion.com/p/41902e5184fb816fac0fefa2048d4a01)를 보존했다.
사용자는 작성한 문서의 본문을 그대로 전송했다고 확인했다. 이후 제공한 담당자 답변에서
GDT 인계 이후 공개 취소 API가 없고 `deleteUnsentReports()`가 GDT 큐를 삭제하지 않음을
확인했다. 전송 Future 완료도 서버 수신 완료를 의미하지 않는다.
지원팀은 자동 수집 상시 false와 동의 확인 후 실행당 한 번 send/delete 결정을 권장했다.
기존 override true 설치는 첫 전환 실행에 자동 전송될 수 있고, false를 저장한 이후
후속 실행부터 비활성화로 시작한다. 이 사실은 내부 테스트 설치의 첫 실행 예외·후속 실행 확인과
철회 안내의 보장 범위에 반영하며, 기존 큐 취소는 답변 대기 항목에서 확정된 SDK 제약으로 변경한다.

2026-10-27 개정 [오류·진단 동의서](versions/crash-diagnostics-consent-2026-10-27.md)에
전송·삭제·취소의 경계를 반영했다. 기존 2026-09-01 원문과 대표 URL은 보존하며 새 날짜 URL을
추가한다. Backend V8로 새 선택 문서를 등록하고 시행일부터 새 문서 동의를 받는다.
처리방침 검토 초안은 동기화했지만 이미 게시된 처리방침의 날짜 원문은 덮어쓰지 않는다.
정적 파일 생성과 DB 등록 준비를 실제 운영 게시·DB 적용 완료로 표시하지 않는다.
새 제어기·동의 서비스의 단위 테스트 통과는 네이티브 전송 큐 취소 또는 실제 기기 검증을
대신하지 않는다. `global_error_handler.dart`의 실제 Firebase 어댑터·플랫폼 초기화는
호스트 단위 테스트에서 실행하지 않은 경계이며 기기에서 재검증해야 한다.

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
- [x] 대표 URL의 게시 내용과 현재 적용 버전 원문 연결 확인 (2026-10-25 브라우저 확인,
  대표 URL과 `2026-09-01` 원문 모두 접근 가능하며 시행일·로그인 처리 항목·원문 URL 표시 일치)
- [x] Apple 로그인 제공 시점에 맞춰 3종 개정 시행일을 `2026-10-27`로 조정하고
  새 원문·해시·대표 URL 생성. 기존 날짜 원문은 보존
- [ ] 운영 DB 등록 정보 정합성 확인 후 대표 URL과 동의 API가 10월 개정 버전·시행일을 반환하는지 확인
- [x] 현재 출시에서는 ATT를 요청하지 않고 IDFA 기반 추적을 사용하지 않으며, 맞춤형 광고 미동의 시 비맞춤형 요청을 사용하는 것으로 확정
- [x] 맞춤형 광고는 선택 동의로 제어하고 비맞춤형 광고에서 발생하는 Google의 기기 직접 처리는
  개인정보 처리방침에 별도 고지
- [x] Runner의 User ID 선언이 Google·Apple 계정 식별자를 모두 포함하는지 소스 기준 검토
- [x] Apple 로그인 포함 unsigned Release 앱에서 플러그인과 Privacy Manifest 24개 포함 재검토
- [x] 배포 서명된 최종 archive에서 Xcode 통합 Privacy Report를 생성하고 App Store Connect 신고와 대조
  (2026-10-25, 업로드된 `1.0.0 (5)`, 14개 유형 대조. Device ID 추적 선언 차이와 검증 한계는 위 기록 참조)
- [x] SDK 13.3.0·ATT 미요청·퍼스트 파티 ID 활성화 구성에 대한 Google SDK 지원 회신 확보,
  현재 구성의 Device ID 추적 No 유지 근거 정리 (2026-10-27). 최종 빌드 대조·심사 Notes 반영은 별도
- [ ] 선택 동의 전·철회 후 네트워크 요청 캡처로 광고·Crashlytics 동작 확인
- [x] 새 수동 전송 모드의 Crashlytics 동의 후 수신 및 미동의·철회 후 미전송 확인
  (2026-10-25 사용자 실기기 확인. 기존 전송 큐 취소와 배포 빌드 전체 검증은 제외)
- [ ] Crashlytics 오프라인 미전송 보고서가 철회 저장 후 재전송되는 실패 해소 및 실기기 재검증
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
