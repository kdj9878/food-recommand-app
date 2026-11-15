# 스토어 데이터 신고 점검표

## 1. 사용 방법

이 문서는 소스와 의존성 잠금 파일을 대조할 때 사용하는 신고 후보와 검토 기준이다. 스토어 콘솔에 그대로
복사하는 정답표가 아니다. Apple은 앱 자체 코드뿐 아니라 포함된 제3자 SDK의 처리를 함께
신고하도록 요구한다.

과거 Device ID 판단·콘솔 저장·App Privacy 공개·Archive 대조와 광고 검증 결과는
[Notion AdMob·스토어 신고 이력](https://app.notion.com/p/41902e5184fb81de9d0bda949356c4a3)에서 관리한다.
현재 구성의 추적 `No` 유지 근거는 [SDK 지원 답변](https://app.notion.com/p/41902e5184fb8142b1e8d48f3b754088)의 적용 구성과
제출할 빌드의 일치 여부를 함께 확인한다. 수집·연결·목적 신고는 별도로 검토하고 SDK 정적 매니페스트는 변경하지 않는다.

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
| Identifiers / Device ID | 앱 생성 기기 ID, GoogleSignIn·광고 SDK 식별자 | App Functionality, Third-Party Advertising, Developer's Advertising or Marketing, Analytics | 예 | 아니요 (현재 구성의 지원 답변 근거) | SDK 지원 회신의 적용 구성과 최종 빌드 일치 확인. 정적 매니페스트는 보존하고 심사 Notes 대조 |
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

### iOS Privacy Manifest 대조 기준

제출할 Archive에서 Apple 로그인 플러그인·Runner·SDK·플러그인의 `PrivacyInfo.xcprivacy` 포함 여부와
각 수집·추적·Required Reason API 선언을 확인한다. SDK 매니페스트만으로 앱의 직접 수집을 설명할 수 없으므로
`ios/Runner/PrivacyInfo.xcprivacy`를 Runner resource로 유지한다.
과거 unsigned Release의 파일 수나 플러그인 포함 결과를 새 배포 서명 Archive의 검증으로 사용하지 않는다.

앱 자체 매니페스트에는 다음 내용을 선언한다.

- 추적 비사용과 빈 추적 도메인
- 계정·세션·동의 증명용 User ID
- 앱 생성 기기 ID
- 선택 동의에 따른 검색 이력
- 좋아요·추천 등 Product Interaction
- People API에서 저장하는 성별·출생연도에 해당하는 Other Data Types
- 모든 앱 직접 수집 항목의 사용자 연결과 비추적

아래는 기존 검토에 사용한 SDK 구성의 선언 기준이다. 최종 잠금 파일·Archive의 SDK 버전과 다르면 표와 신고 후보를 다시 대조한다.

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

배포 서명된 제출 후보에서 `Product > Archive` 후 Organizer의 privacy report를 생성한다.
Apple 로그인 플러그인·외부 ID를 포함한 Runner 선언과 위 SDK 기준, 실제 네트워크 캡처 및
App Store Connect 답변을 대조한다. 통합 보고서는 정적 선언의 집계이며 실제 전송·서버 처리의 증명과 구분한다.

### 추적 신고 재검토 항목

- iOS ATT 권한 요청 미구현
- 제3자 광고 SDK·미디에이션 어댑터는 없으나 AdMob 계정에서 허용된 Google 인증 광고 소스에
  비맞춤형 RTB 요청의 user agent·축약 IP 주소 등이 전달될 수 있음
- Google Mobile Ads의 IDFA 사용 조건 미충족, Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자는 처리 가능
- 현재 요청은 비맞춤형 또는 일반 요청이며 제한 광고와 Google 인증 CMP는 미구현
- 맞춤형 광고 자체 동의와 ATT 승인은 별개. 현재 구성의 타사 데이터 결합·추적 No 신고에 관한
  Google SDK 지원 답변의 적용 구성을 확인하고 설정 변경 시 재검토
- Google Mobile Ads 매니페스트의 Device ID 추적 선언은 그대로 유지. 최종 통합 Privacy Report의
  정적 선언과 실제 신고의 차이는 지원 답변을 근거로 App Review Notes에 설명

현재 앱은 ATT를 요청하지 않아 IDFA 기반 앱·웹 간 추적 조건을 충족하지 않는다. 그러나 Google
Mobile Ads가 Publisher first-party ID·IDFV 등 앱·개발자 범위 식별자와 광고 상호작용을 처리하고
광고 수요 사업자에게 일부 신호를 보낼 수 있으므로 Device ID, Product Interaction과 Advertising
Data의 수집·연결·공유를 신고 후보에서 제외하지 않는다. 추적 여부는 Apple의 추적 정의와 실제
SDK privacy report를 대조해 제출 직전에 확정한다.

### Device ID와 통합 Privacy Report 재검토

1. 제출할 Archive의 버전·빌드 번호·Bundle ID·기기군·SDK·Privacy Manifest와 ATT·식별자 전달·광고 소스 구성을 확정한다.
2. Organizer에서 해당 Archive의 `Generate Privacy Report`로 보고서를 내보내고 파일명·SHA-256·생성 시점을 검토 기록에 남긴다.
3. 앱·SDK 선언의 데이터 유형, 연결 여부와 목적 합집합을 콘솔 신고와 대조한다. 선언이 서로 다르면 데이터별 실제 처리 범위를 확인한다.
4. 광고 SDK의 정적 추적 선언과 현재 신고가 다르면 실제 구성·제공자 회신의 적용 범위·네트워크 관찰의 한계를 함께 검토한다. 매니페스트·서명은 수정하지 않는다.
5. SDK·ATT·IDFA·미디에이션·계정 식별자 전달·광고 소스·AdMob 설정이 달라지면 기존 답변을 재사용하지 않는다. 실제 추적이 확인되면 필요한 ATT 동작과 신고를 함께 검토한다.
6. 콘솔 저장, App Privacy Publish, 앱 버전 심사 제출과 출시를 구분해 기록한다. 공개·약정 동의와 심사 제출은 별도 명시적 실행 범위에 따른다.

`ATT 미요청 = 비추적`, `퍼스트 파티 ID 활성화 = 추적`으로 단정하지 않는다.
Device ID의 추적 `No`가 식별자 미수집·미공유를 뜻하지 않으며 목적·연결·광고 사업자 처리는 별도로 검토한다.
제공자 지원이 필요하면 한국 배포·SDK 버전·ATT 상태·first-party ID·미디에이션·계정 ID 전달 여부와
미동의·거부·철회 시 NPA, 동의 시 일반 요청의 두 경로를 명시한다.

검토 근거는 [SDK 지원 답변](https://app.notion.com/p/41902e5184fb8142b1e8d48f3b754088),
[Google first-party 식별자 설명](https://support.google.com/admob/answer/14199649?hl=en),
[Google iOS Privacy strategies](https://developers.google.com/admob/ios/privacy/strategies),
[Google 데이터 공개](https://developers.google.com/admob/ios/privacy/data-disclosure),
[Apple App Privacy](https://developer.apple.com/app-store/app-privacy-details/)를 실제 제출 구성과 대조한다.

### 실기기 동의·광고 검증 절차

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

| 시나리오 | 확인 기준 |
| --- | --- |
| 게스트·미동의·거부·철회 | 배너·전면 요청의 명시적 `npa=1`과 실제 로드·표시·노출 확인. HTTP 성공만으로 제공자 서버 처리를 증명하지 않음 |
| 광고 동의 후 | 기존 NPA 요청과 일반 요청 전환을 비교. URL의 `npa` 부재나 앱 로그 `npa=0`을 맞춤 광고·ATT 승인·비추적의 증명으로 사용하지 않음 |
| 준비된 광고 철회 | 기존 번호 loaded 후 consent_changed 폐기, 새 NPA 광고 표시·노출 및 기존 번호의 표시 없음 확인 |
| 늦은 응답 | 응답 순서를 역전해 기존 stale_response 폐기와 새 NPA 광고 표시·노출 확인. timeout 실패를 늦은 성공 응답 폐기로 기록하지 않음 |
| 일반 출시 빌드 | 운영 계정·앱 연결·광고 설정을 확인한 최종 Archive에서 배너·전면 표시를 별도 확인. 개발·Profile·테스트 광고 결과로 대신하지 않음 |

과거 요청 수·시각·사용자 수행 확인과 캡처의 한계는 [Notion AdMob·스토어 신고 이력](https://app.notion.com/p/41902e5184fb81de9d0bda949356c4a3)에 보존한다.
새 검증에는 시점·버전·빌드·SDK·환경·설치 상태·관찰 기간·증적 유무를 기록한다. 실제 식별자·인증정보·응답 원문은 제외한다.

Crashlytics의 과거 정상 수신·철회·조회 실패·계정 전환·지연 수신 결과와 당시 SDK 분석은
[Notion Crashlytics 검증 이력](https://app.notion.com/p/41902e5184fb81bbadf1f1652372c88d)에서 관리한다.

### Crashlytics 수동 전송과 재검증 기준

`CrashDiagnosticsConsentController`는 자동 수집을 활성화하지 않고 초기화 시 SDK override를 `false`로 저장한다.
handler 연결 직후의 임시 미동의로 보고서를 지우지 않으며, 서버 동의 조회 완료 또는 게스트 확정 후
실행당 한 번만 SDK 보고서를 조회한다. 이전 실행 적격 마커와 현재 동의가 모두 참일 때만
`sendUnsentReports()`를 호출하고 그 외의 이전 보고서는 `deleteUnsentReports()`로 폐기한다.
조회·저장 실패는 전송 차단으로 처리한다.

마커는 사용자 식별자가 없는 로컬 boolean이며 초기화 즉시 기본 미적격으로 저장한다.
동의 복원 실패·중도 종료는 다음 전송 대상에서 제외한다. 미동의·게스트·철회·로그아웃을 한 번이라도
거친 실행은 재동의해도 적격으로 되돌리지 않는다. 첫 동의·재동의 후 앱을 재실행한 뒤 새 충돌을
발생시키고 다시 실행해야 정상 수신 경로를 확인할 수 있다.
보고서 조회·동의 변경은 직렬화하고 조회 대기 중 철회가 오래된 동의로 전송되지 않도록 한다.
실행당 한 번 처리하는 send/delete 결정을 반복하지 않으며 전송·삭제 실패 실행은 미적격으로 유지한다.

이미 GDT에 인계된 업로드·재시도는 공개 API로 취소할 수 없다. 자동 수집 비활성화는 다음 실행에 적용되며
`deleteUnsentReports()`는 자동 수집이 비활성화된 SDK 자체 보관 보고서에만 적용된다.
저장된 override가 `true`인 설치의 첫 Firebase 초기화에서는 이전 보고서가 전송될 수 있으므로
`false` 저장 이후 후속 실행과 구분한다. 비공개 큐·SDK 파일 조작으로 회피하지 않는다.
지원 답변의 범위는 [Notion Firebase 문의 기록](https://app.notion.com/p/41902e5184fb816fac0fefa2048d4a01)을 참고한다.

| 시나리오 | 확인 기준 |
| --- | --- |
| 동의 후 정상 수신 | 동의 저장 → 종료·재실행·로그인 복원 → 새 충돌 → 재실행 뒤 해당 빌드·표식의 Firebase 수신 확인 |
| 미동의·철회·재동의 | 미동의 기간의 충돌 미수신과 재동의 이후 적격한 새 실행의 충돌 수신을 구분 |
| 동의 조회 실패 | `API_PROXY`로 동의 API 차단 확인, 보고서 호스트는 차단하지 않은 상태에서 전송 보류 관찰. 차단 해제 뒤 적격한 새 충돌의 정상 수신도 확인 |
| 로그아웃·계정 전환 | 게스트 재실행과 동의 ON인 A에서 로그아웃 후 동의 OFF인 B의 충돌·재실행 관찰을 구분. 서버의 A 동의 삭제나 A 보고서 전환을 검증한 것으로 확대하지 않음 |
| 조회 대기 중 철회 | 제어기 테스트에서 조회 결과를 보류한 뒤 `apply(false)` 적용, 전송 0회·삭제 1회·실행 적격 false 검증 |
| 기존 설치 전환 | 배포 이력·SDK override 상태로 적용 여부 판단. 첫 전환 실행과 false 저장 후 후속 실행을 별도로 기록 |
| 최종 출시 빌드 | 테스트 옵션 제거·운영 설정·정상 기능·공개 문서·신고 대조. 내부 Release의 성공 기록으로 대신하지 않음 |

초기화 완료 전에는 설정 화면에 접근할 수 없으므로 제어기 경합 테스트를 Charles 실기기 재현으로 기록하지 않는다.
게스트는 로그인 전용 충돌 메뉴에 접근할 수 없으므로 게스트 재실행 관찰을 게스트 새 충돌 생성으로 기록하지 않는다.
실제 Firebase 어댑터·플랫폼 초기화와 네이티브 SDK 전송·재시도는 호스트 단위 테스트가 대신하지 않는 경계다.

실행·업로드와 증적 기록은 [내부 TestFlight 충돌 검증](internal-testflight-crash-verification.md),
최종 Archive 확인은 [최종 출시 점검 순서](release-verification-checklist.md)를 따른다.
[Firebase Crashlytics iOS API](https://firebase.google.com/docs/reference/ios/firebasecrashlytics/api/reference/Classes/FIRCrashlytics)의 계약을 함께 확인한다.
이미 게시한 날짜별 정책 원문은 덮어쓰지 않고 변경 시 새 버전·등록·게시 정합성을 검토한다.

## 4. Android 출시 결정 시 재검토 항목

Android는 출시 계획이 없으므로 Google Play Data Safety 신고 대상이 아니다. 아래 내용은
향후 Android 출시를 결정할 경우 SDK, 매니페스트, 광고 식별자 제어와 Google Play Data
Safety 신고를 당시 빌드와 최신 정책 기준으로 새로 검토한다. 현재 iOS 신고 내용에서 Android
구현을 추론하지 않는다.

## 5. 출시별 점검 기준

아래 항목은 매 제출 빌드의 확인 기준이다. 과거 완료 표시는 Notion 이력에 보존하며,
새 결과·미완료·해당 없음의 근거를 [Notion AdMob·스토어 신고 이력](https://app.notion.com/p/41902e5184fb81de9d0bda949356c4a3)에 기록한다.

- 운영자·보호책임자·문의 경로, 데이터 인벤토리·처리 근거·보존·삭제와 실제 소스 일치
- Google·Apple 로그인, 토큰 보관·철회·선택 프로필·이력·광고·진단 데이터의 유형·연결·목적·추적 신고 대조
- 국외 처리의 공개 가능한 범위·수신자·목적·보유기간과 제공자 최신 자료·계정의 허용 광고 소스 확인. 미공개 국가·보유기간을 추정하지 않음
- 앱 직접 수집과 SDK·Required Reason API 선언, Apple 로그인 플러그인과 제출 Archive의 매니페스트 포함·통합 Privacy Report 대조
- SDK 지원 답변의 적용 구성과 실제 SDK·ATT·first-party ID·식별자 전달·미디에이션·광고 소스 일치. 변경 시 재검토
- 현재 시행 약관·처리방침·선택 동의 원문과 공개 URL·앱 진입 경로·DB/API 문서 버전·시행일·해시 일치. 예정 문서 등록과 실제 전환 구분
- AdMob 계정 승인·스토어 연결·앱 준비 상태·app-ads.txt·실제 광고 표시를 각각 확인
- 선택 동의 전·후·철회·조회 실패·로그아웃·계정 전환의 광고·Crashlytics 동작과 실기기 경계 검증
- 기존 자동 수집 override 설치의 적용 여부와 첫 전환 실행 제약 기록. GDT 큐 취소 불가를 해결된 것으로 표시하지 않음
- 최종 빌드의 테스트 옵션 제거·운영 설정·정상 기능 확인. [최종 출시 점검](release-verification-checklist.md)과 대조
- 제출 화면·신고 검토일·빌드·SDK 버전·Privacy Report·캡처 유무·검증 범위·남은 항목 기록

Crashlytics 결과는 [별도 검증 이력](https://app.notion.com/p/41902e5184fb81bbadf1f1652372c88d)에 기록한다.
문서·정적 사이트 생성, DB 등록 준비, App Privacy 공개, 앱 심사 제출과 출시의 완료 여부는 각각 확인한다.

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
