# 외부 사업자 개인정보 처리 및 국외 이전 확정 체크리스트

## 1. 목적

Google Sign-In, Google People API, Firebase Crashlytics와 Google Mobile Ads가 처리하는
사용자 데이터를 출시 빌드 기준으로 확인하고, 처리위탁·제3자 제공·해외 사업자의 직접 수집과
국외 이전 여부를 확정하기 위한 절차를 정의한다.

이 문서는 조사와 의사결정을 위한 내부 체크리스트다. 확인되지 않은 국가, 계약 상대방 또는
법적 근거를 대외 개인정보 처리방침에 기재하지 않는다.

## 2. 완료 조건

다음 내용이 서비스별로 증적과 함께 확정되면 점검을 완료한다.

- 실제 출시 빌드에 포함된 SDK와 버전
- 이전 또는 처리되는 개인정보 항목
- 개인정보를 처리하는 사업자와 연락처
- 처리위탁, 제3자 제공 또는 해외 사업자의 직접 수집 여부
- 개인정보가 처리되는 국가
- 전송 시점과 TLS 등 전송 방법
- 처리 목적과 최대 보유·이용 기간
- 적용할 법적 근거와 별도 동의 필요 여부
- 사용자의 거부·철회 방법과 거부에 따른 기능 영향
- 개인정보 처리방침과 스토어 신고 반영 결과

법적 분류와 고지 방식은 개인정보 담당자 또는 법률 전문가의 검토를 거쳐 확정한다.

체크 항목의 중요도 표시는 다음 기준을 사용한다.

- **출시 전 필수**: iOS 출시 또는 해당 외부 기능 활성화 전에 완료할 항목
- **필수 아님**: 규제·플랫폼 요건의 직접 완료 조건은 아니며 증적 보강이나 지원 문의를 위한 항목

`필수 아님` 항목을 생략하더라도 관련 법정 고지나 플랫폼 검증 의무가 면제되는 것은 아니다.
같은 결론을 공식 자료, 콘솔 설정, 기능 비활성화 또는 전문가 검토로 확정해야 할 수 있다.

## 3. 권장 대응 순서

### 3.1 출시 대상과 SDK 범위 확정

- [x] **출시 전 필수** — 출시 플랫폼과 최소 지원 버전 확정
- [x] **출시 전 필수** — 의존성 잠금 파일 기준 Google 관련 SDK 이름과 버전 기록
- [x] **출시 전 필수** — Firebase에서 실제 초기화되는 제품 목록 확인
- [x] **출시 전 필수** — 출시 빌드의 AdMob 미디에이션 어댑터와 제3자 광고 SDK 포함 여부 확인
- [x] **출시 전 필수** — AdMob 콘솔의 미디에이션 그룹과 입찰·폭포식 광고 소스 확인
- [x] **출시 전 필수** — 개발·테스트 전용 SDK와 운영 빌드 포함 SDK 구분

산출물은 플랫폼별 SDK 목록, 버전과 활성화 조건이다.

#### 확정 결과

| 항목 | 확정 내용 | 코드 근거 |
| --- | --- | --- |
| 출시 플랫폼 | iOS만 출시 | Android 출시 계획 없음 |
| 최소 지원 버전 | iOS 15.0 이상 | `ios/Podfile`, Runner Xcode 프로젝트의 `IPHONEOS_DEPLOYMENT_TARGET` |
| 대상 기기 | iPhone 전용 | Runner Xcode 프로젝트의 모든 빌드 구성에서 `TARGETED_DEVICE_FAMILY = "1"` |
| Android | 출시·스토어 신고 범위에서 제외 | 출시 계획이 생기면 별도 재검토 |

현재 `pubspec.yaml`의 앱 버전은 `1.0.0+1`이다. App Store 제출 시 마케팅 버전과 빌드
번호가 변경될 수 있으므로 각 출시 증적에는 실제 아카이브 값을 별도로 기록한다.

#### Google 관련 SDK 버전

2026-08-14의 `pubspec.lock`과 `ios/Podfile.lock`을 기준으로 확인한 결과다. `pubspec.yaml`의
버전 범위가 아니라 잠금 파일에 기록된 실제 해석 버전을 사용한다.

| Flutter 패키지 | 버전 | 의존 관계 | 주요 용도 |
| --- | --- | --- | --- |
| `google_sign_in` | 7.2.0 | 직접 | Google 로그인과 OAuth 권한 요청 |
| `google_sign_in_ios` | 6.3.0 | 전이·iOS 구현 | Google Sign-In iOS 연결 |
| `google_mobile_ads` | 9.0.0 | 직접 | Google Mobile Ads 연결 |
| `firebase_core` | 4.12.1 | 직접 | Firebase 초기화 |
| `firebase_crashlytics` | 5.2.6 | 직접 | 오류·진단 선택 동의 기반 충돌 수집 |

Google People API 전용 Flutter 또는 CocoaPods SDK는 포함하지 않는다. People API 조회는
`google_sign_in`에서 받은 OAuth Access Token과 Dart `HttpClient`를 사용한 HTTPS 요청으로
구현되어 있어 별도 잠금 버전이 없다.

| iOS CocoaPod | 버전 | 도입 경로 | 개인정보 점검 관련성 |
| --- | --- | --- | --- |
| `GoogleSignIn` | 9.1.0 | `google_sign_in_ios` | Google 계정 인증 |
| `Google-Mobile-Ads-SDK` | 13.3.0 | `google_mobile_ads` | 광고 요청·측정과 광고 식별자 처리 후보 |
| `GoogleUserMessagingPlatform` | 3.1.0 | Google Mobile Ads SDK | 광고 개인정보 선택 지원 구성 요소 |
| `Firebase/CoreOnly`·`FirebaseCore` | 12.15.0 | `firebase_core` | Firebase 앱 초기화 |
| `Firebase/Crashlytics`·`FirebaseCrashlytics` | 12.15.0 | `firebase_crashlytics` | 충돌·진단 정보 처리 |
| `FirebaseInstallations` | 12.15.0 | Firebase Crashlytics | Firebase Installation ID 처리 |
| `FirebaseSessions` | 12.15.0 | Firebase Crashlytics | Firebase 세션 식별자 처리 |
| `GoogleDataTransport` | 10.1.0 | Firebase Crashlytics | 진단 데이터 전송 지원 |
| `GoogleUtilities` | 8.1.0 | Firebase·Google SDK | 환경·로깅·설정 지원 |

다음 지원 라이브러리도 iOS 잠금 파일에 전이 의존성으로 포함된다.

| 지원 라이브러리 | 버전 | 상위 SDK |
| --- | --- | --- |
| `AppAuth` | 2.0.0 | Google Sign-In |
| `AppCheckCore` | 11.2.0 | Google Sign-In |
| `GTMAppAuth` | 5.0.0 | Google Sign-In |
| `GTMSessionFetcher` | 3.5.0 | Google Sign-In |
| `FirebaseCoreExtension`·`FirebaseCoreInternal` | 12.15.0 | Firebase |
| `FirebaseRemoteConfigInterop` | 12.15.0 | Firebase Crashlytics |
| `nanopb` | 3.30910.0 | Firebase·GoogleDataTransport |
| `PromisesObjC`·`PromisesSwift` | 2.4.0 | Firebase·Google SDK |

현재 `Podfile.lock`에는 Google Mobile Ads SDK와 UMP 외의 제3자 광고 미디에이션 어댑터가
기록되어 있지 않다. 미디에이션 사용 여부는 AdMob 콘솔 설정과 운영 빌드에서도 별도로
확인한다.

버전 증적 파일:

- Flutter 패키지: 저장소 루트 `pubspec.lock`
- iOS 네이티브 SDK와 전이 의존성: `ios/Podfile.lock`
- CocoaPods 도구 버전: 1.16.2

의존성을 갱신하거나 `pod install` 결과가 변경되면 이 표의 확인일과 버전을 함께 갱신한다.

#### Firebase 초기화 제품

2026-08-14의 iOS 앱 시작 코드, 등록 플러그인과 잠금 파일을 함께 확인한 결과다.

| 구분 | 제품·구성 요소 | 초기화 및 사용 상태 | 코드 근거 |
| --- | --- | --- | --- |
| 명시적 초기화 | Firebase Core | iOS 앱 시작마다 개발·운영 환경에 맞는 Firebase 앱 초기화 | `configureGlobalErrorHandling()`의 `Firebase.initializeApp()` |
| 명시적 초기화 | Firebase Crashlytics | Firebase 초기화 직후 인스턴스 연결, 오류·진단 동의 상태에 따라 수집 전환 | `FirebaseCrashlytics.instance`, `setCrashlyticsCollectionEnabled()` |
| Crashlytics 내부 구성 | Firebase Installations | Crashlytics 전이 의존성으로 설치 식별 지원 | `FirebaseInstallations` 12.15.0 |
| Crashlytics 내부 구성 | Firebase Sessions | Crashlytics 전이 의존성으로 세션 식별 지원 | `FirebaseSessions` 12.15.0 |
| 연결 전용 구성 | Firebase Remote Config Interop | Crashlytics 전이 라이브러리만 포함, Remote Config 제품 API 초기화·호출 없음 | `FirebaseRemoteConfigInterop` 12.15.0 |

Firebase Analytics, Authentication, App Check, Cloud Messaging, Firestore, Performance
Monitoring, Realtime Database, Remote Config와 Storage용 Flutter 패키지 또는 제품 API 호출은
현재 iOS 앱에서 확인되지 않았다. `AppCheckCore`는 Google Sign-In iOS SDK의 전이 의존성이며
Firebase App Check 제품을 활성화한 근거가 아니다.

Crashlytics는 SDK 기본값에 의존하지 않고 네이티브 시작 시점부터 선택 동의 방식으로
동작하도록 `ios/Runner/Info.plist`의 `FirebaseCrashlyticsCollectionEnabled`를 `false`로
설정한다. 2026-10-25 개선 코드에서는 런타임도 항상 `false`를 유지하고 서버 동의 복원 후
이전 실행의 적격 보고서를 명시적으로 전송·삭제한다. 이미 전송 큐에 넘긴 보고서의 취소와
이전 자동 수집 `true`가 남은 설치의 첫 전환은 보장하지 않는다.

확인 범위와 한계:

- 소스·잠금 파일 기준 목록이며 Firebase Console에서 연결된 제품 목록은 별도 확인 대상
- Crashlytics의 실제 최초 실행·동의·철회 네트워크 전송은 3.3절 캡처 절차에서 검증
- Firebase 또는 FlutterFire 의존성 변경 시 초기화 목록과 내부 구성 요소 재확인

#### AdMob 미디에이션과 광고 소스

2026-08-14의 Flutter·iOS 잠금 파일, 광고 초기화 코드와 iOS 설정을 기준으로 확인한
결과다.

| 확인 항목 | 결과 | 근거 |
| --- | --- | --- |
| Flutter 광고 패키지 | `google_mobile_ads` 9.0.0만 포함 | `pubspec.lock` |
| iOS 광고 SDK | `Google-Mobile-Ads-SDK` 13.3.0 포함 | `ios/Podfile.lock` |
| 동의 지원 SDK | `GoogleUserMessagingPlatform` 3.1.0 포함 | `ios/Podfile.lock` |
| 제3자 미디에이션 어댑터 | 포함 내역 없음 | `ios/Podfile.lock`, `ios/Pods` 설치 결과 |
| 제3자 광고 Flutter 패키지 | 포함 내역 없음 | `pubspec.lock` |
| 커스텀 이벤트·광고 어댑터 구현 | 구현 내역 없음 | `lib/`, `ios/Runner` 코드 검색 |
| 광고 형식 | 배너와 전면 광고 | `AdBannerView`, `InterstitialAdService` |
| AdMob 콘솔 미디에이션 그룹 | `AdMob(기본)`만 존재, 사용자 생성 그룹 없음 | AdMob 콘솔 미디에이션 그룹 목록 |
| AdMob 콘솔 입찰 광고 소스 | 별도로 설정한 제3자 입찰 소스 없음 | AdMob 콘솔 입찰 소스 목록 |
| AdMob 콘솔 폭포식 광고 소스 | 설정 내역 없음 | AdMob 콘솔 폭포식 구조 소스 목록 |

출시 빌드의 의존성과 소스 기준으로는 Google Mobile Ads 및 Google UMP 외의 제3자 광고
SDK나 미디에이션 어댑터가 없다. 따라서 현재 빌드에 포함된 제3자 광고 SDK는 없는 것으로
확정한다.

2026-08-14 AdMob 콘솔에서 사용자 생성 미디에이션 그룹이 없고 `AdMob(기본)` 그룹만
존재함을 확인했다. 별도로 설정한 제3자 입찰 광고 소스와 폭포식 광고 소스도 없다.

입찰 소스 화면에는 AdMob 네트워크의 승인된 구매자 407개가 자동으로 표시된다. 이는 Google이
AdMob 네트워크 안에서 관리하는 구매자 목록이며, 메추리가 별도로 구성한 미디에이션 광고
소스나 앱에 포함된 제3자 SDK를 의미하지 않는다. 다만 광고 요청 데이터가 승인된 구매자의
입찰에 사용되는 범위는 Google Mobile Ads의 광고 처리와 데이터 공개 항목에서 계속 검토한다.

향후 사용자 생성 미디에이션 그룹이나 제3자 광고 소스를 추가하면 해당 사업자의 iOS
어댑터·SDK, 처리 데이터, 개인정보 역할, 처리 국가와 스토어 신고 항목을 출시 전에 다시
확인한다. 증적에는 확인일, 앱과 광고 단위를 식별할 수 있는 마스킹된 정보 및 콘솔 화면을
보관하고 광고 단위 ID나 계정 식별자는 문서에 원문으로 기록하지 않는다.

#### 개발·테스트와 운영 빌드 구분

2026-08-14의 `pubspec.yaml`, `pubspec.lock`, `ios/Podfile.lock`, Xcode 빌드 구성과 앱
초기화 코드를 기준으로 확인한 결과다.

`google_sign_in`, `google_mobile_ads`, `firebase_core`와 `firebase_crashlytics`는 모두
런타임 의존성이므로 Debug, Profile, `crashlyticsTest`와 Release iOS 빌드에 동일한 SDK와
버전이 포함된다. 개발·테스트 빌드에만 추가되는 Google 또는 제3자 런타임 SDK는 없다.

| 구분 | Debug | Profile | `crashlyticsTest` | Release |
| --- | --- | --- | --- | --- |
| 용도 | 로컬 개발·기능 확인 | 운영 환경 성능 확인 | Crashlytics 강제 충돌 확인 | App Store 제출 후보 |
| 번들 ID | 개발용 | 운영용 | 개발용 | 운영용 |
| Firebase 프로젝트 | 개발 | 운영 | 개발 | 운영 |
| Firebase·Crashlytics SDK | 포함 | 포함 | 포함 | 포함 |
| Google Sign-In SDK | 포함 | 포함 | 포함 | 포함 |
| Google Mobile Ads·UMP SDK | 포함 | 포함 | 포함 | 포함 |
| AdMob 광고 단위 | Google 테스트 단위 | Google 테스트 단위 | Google 테스트 단위 | 메추리 운영 단위 |
| Crashlytics 테스트 메뉴 | 표시 | 미표시 | 표시 | 미표시 |
| API URL | 로컬 HTTP 허용 | 로컬 HTTP 허용 | 로컬 HTTP 허용 | HTTPS 필수 |

Firebase 환경은 `BuildFeatures.usesDevelopmentFirebase`와 `firebase.json`의 iOS 빌드 구성으로
구분한다. Debug 또는 `ENABLE_CRASHLYTICS_TEST=true` 빌드는 개발 Firebase 옵션을 사용하고,
일반 Profile과 Release는 운영 Firebase 옵션을 사용한다. `crashlyticsTest` 구성은 Profile
모드이지만 개발 Firebase 프로젝트와 강제 충돌 메뉴를 사용하므로 출시 빌드로 배포하지 않는다.

광고 SDK 자체는 모든 구성에 포함되고 `AdUnitIds`가 `kReleaseMode`에 따라 광고 단위만
전환한다. Debug, Profile과 `crashlyticsTest`는 Google 테스트 광고 단위를 사용하며 Release만
메추리 운영 광고 단위를 사용한다. 현재 `Info-Debug.plist`와 운영 `Info.plist`는 동일한 운영
AdMob 앱 ID를 사용하므로 개발 빌드의 광고 요청을 완전히 별도 AdMob 앱으로 격리한 구성은
아니다. 테스트 광고 단위를 사용하는 사실과 별개로, 향후 개발용 AdMob 앱 ID를 분리하면 이
항목과 콘솔 증적을 갱신한다.

`flutter_test`, `flutter_lints`와 테스트에서만 직접 사용하는
`flutter_secure_storage_platform_interface`는 `dev_dependencies`다. 앱 런타임 코드에서
가져오지 않으며 App Store 제출용 Release 앱의 기능 SDK 목록에서 제외한다. `test/`의 fake,
mock과 fixture도 운영 앱의 데이터 처리 주체나 외부 SDK로 분류하지 않는다.

출시 전에는 Release 아카이브의 번들 ID, Firebase 프로젝트, 광고 단위와 API URL을 다시
대조한다. 특히 `crashlyticsTest` 아카이브와 일반 Profile 빌드를 App Store 제출 후보로
사용하지 않는다.

### 3.2 설정과 계약 상대방 확인

- [x] **출시 전 필수** — Google Cloud, Firebase와 AdMob 콘솔의 계정 국가·사업자 정보 확인
- [x] **출시 전 필수** — 현재 적용되는 Google APIs, Firebase와 광고 약관 버전 보관
- [x] **출시 전 필수** — 계약 상대방의 법인명, 주소와 개인정보 문의 연락처 확인
- [x] **출시 전 필수** — Firebase 하위 처리자 목록과 변경 통지 수신 방법 확인
- [x] **출시 전 필수** — 데이터 리전 선택 가능 여부와 실제 선택값 확인

계약 상대방 소재지와 실제 데이터 처리 국가는 동일하다고 가정하지 않는다. Firebase는 별도
데이터 위치 선택 기능이 없는 서비스에서 Google 또는 대리인이 시설을 운영하는 장소에서
데이터를 처리할 수 있다고 안내한다.

#### 콘솔 계정과 사업자 확인 결과

2026-08-14에 동일한 Google 계정으로 Google Cloud, Firebase와 AdMob 콘솔을 확인한
결과다. 계정 이메일, 게시자 ID, 고객 ID, 프로젝트 번호와 결제 프로필 식별자는 증적에서
마스킹하고 이 문서에 기록하지 않는다.

| 서비스 | 콘솔 확인 결과 | 계정 국가·사업자 판단 |
| --- | --- | --- |
| Google Cloud 운영 프로젝트 | 연결된 결제 계정 없음 | 결제 주소 기반 국가와 계약 법인을 콘솔에서 특정할 수 없음 |
| Google Cloud 개발 프로젝트 | 연결된 결제 계정 없음 | 결제 주소 기반 국가와 계약 법인을 콘솔에서 특정할 수 없음 |
| Firebase 운영 프로젝트 | Spark 무료 요금제, 운영 iOS 앱 연결 | 별도 Firebase 결제 국가 없음 |
| Firebase 개발 프로젝트 | Spark 무료 요금제, 개발 iOS 앱 연결 | 별도 Firebase 결제 국가 없음 |
| AdMob | 지급 계정 `애드센스(대한민국)`, USD, `Asia/Seoul` | 지급 프로필 국가는 대한민국 |

Google Cloud와 Firebase의 개발·운영 프로젝트에는 결제 계정이 연결되어 있지 않다. 따라서
AdMob 지급 프로필의 대한민국 국가 설정을 Cloud 또는 Firebase 프로젝트의 결제 국가로 간주하지
않는다. 향후 Blaze 요금제 전환이나 Cloud 결제 계정 연결 시 결제 프로필 국가와 계약 법인을
다시 확인한다.

Google의 현재 계약 법인 안내는 Google Cloud Platform과 Firebase Paid Services의 계약
법인을 고객의 결제 주소에 따라 결정한다. 대한민국 결제 주소에는 `Google Cloud Korea LLC`가
표시되지만, 현재 프로젝트에는 결제 주소가 없으므로 이 법인을 현재 Cloud·Firebase 계약
상대방으로 확정하지 않는다.

Firebase Crashlytics 전용 약관은 개인의 거주지 또는 사업자의 주된 사업장 소재지가 APAC이면
`Google Asia Pacific Pte. Ltd.`를 계약 상대방으로 규정한다. 운영자의 실제 거주지 또는 주된
사업장이 대한민국인 현재 운영 조건에서는 이 법인이 적용된다.

AdMob 계정은 대한민국 지급 프로필이며 Google 공식 AdMob 안내에서 대한민국을
`Google Asia Pacific Pte. Ltd.` 계약 대상 국가로 분류한다. 따라서 현재 AdMob 계약
상대방은 이 법인으로 기록한다. 이는 Google이 실제 광고 데이터를 처리하는 국가나 승인된
구매자의 소재지를 뜻하지 않는다.

새 AdMob 계정에는 iOS 앱과 배너·전면 광고 단위가 각각 등록되어 있으며 앱 ID와 광고 단위
ID가 현재 소스 설정과 일치한다. 계정 인증은 진행 중이고 앱은 스토어 미연결로 검토가 필요해
광고 게재가 제한된 상태다. 계정 인증과 App Store 연결·앱 승인이 완료되기 전에는 운영 광고
게재가 준비됐다고 판단하지 않는다.

#### 적용 약관과 정책 버전

2026년 8월 14일에 현재 적용되는 공개 문서의 버전과 확인 URL을 다음과 같이 기록했다. Google이
별도 버전 번호를 부여하지 않은 문서는 공식 페이지의 최종 수정일 또는 확인일을 버전 기준으로
사용한다. 계정에서 별도로 수락한 약관이 표시되면 해당 수락일과 문서 링크를 이 표에 추가한다.

| 적용 서비스 | 문서 | 기록한 버전 |
| --- | --- | --- |
| Google Sign-In·People API | [Google APIs 이용약관](https://developers.google.com/terms) | 최종 수정 2021-11-09 |
| Google Sign-In·People API | [Google API 서비스 사용자 데이터 정책](https://developers.google.com/terms/api-services-user-data-policy) | 최종 수정 2024-02-15 |
| Google Sign-In·People API | [OAuth 2.0 정책](https://developers.google.com/identity/protocols/oauth2/policies) | 최종 수정 2025-12-15 |
| Google 서비스의 직접 처리 | [Google 개인정보처리방침](https://policies.google.com/privacy?hl=ko&gl=kr) | 발효 2026-05-26 |
| Firebase 전체 약관 연결 | [Firebase 서비스 이용약관](https://firebase.google.com/terms/) | 최종 수정 2026-05-01 |
| Firebase Crashlytics | [Crashlytics·App Distribution 이용약관](https://firebase.google.com/terms/crashlytics) | 최종 수정 2023-06-01 |
| Firebase Crashlytics | [Firebase 데이터 처리 및 보안 약관](https://firebase.google.com/terms/data-processing-terms/) | 최종 수정 2024-08-21 |
| Firebase Crashlytics | [Firebase 하위처리자 목록](https://firebase.google.com/terms/subprocessors) | 최종 수정 2021-09-23 |
| Google Mobile Ads | [대한민국 AdSense 온라인 서비스 약관 선택 페이지](https://adsense.google.com/adsense/terms?hl=ko_KR) | 공개 버전 날짜 미표시, 2026-08-14 확인 |
| Google Mobile Ads | [AdMob 프로그램 정책 변경 기록](https://support.google.com/admob/answer/9391084) | 날짜별 변경 기록, 2026-08-14 확인 |

AdMob에는 AdSense 온라인 서비스 약관과 AdMob·AdSense 프로그램 정책이 함께 적용된다. 공개
약관 선택 페이지는 개정일을 표시하지 않으므로 확인일만으로 수락 이력을 대체하지 않는다.
AdMob 콘솔에서 새 약관 동의를 요구하면 수락 전에 문서와 표시 일자를 별도 증적으로 보관한다.

#### 계약 상대방과 개인정보 문의처

| 서비스 | 현재 계약 상대방 | 공식 주소 | 개인정보 문의처 |
| --- | --- | --- | --- |
| Google Sign-In·People API | Google LLC | 1600 Amphitheatre Parkway, Mountain View, California 94043, United States | [Google 개인정보 문의](https://support.google.com/policies/troubleshooter/7575787) |
| Firebase Crashlytics | Google Asia Pacific Pte. Ltd. | 8 Marina View, Asia Square 1, #30-01, Singapore 018960 | [Firebase 데이터 보호 문의](https://firebase.google.com/support/privacy/dpo) |
| Google Mobile Ads | Google Asia Pacific Pte. Ltd. | Mapletree Business City II, 70 Pasir Panjang Road, #03-71, Singapore 117371 | [AdMob 고객지원](https://support.google.com/admob/gethelp), [Google 개인정보 문의](https://support.google.com/policies/troubleshooter/7575787) |

Google APIs 이용약관은 추가 약관에 다른 법인이 명시되지 않는 한 Google LLC를 `Google`로
정의한다. Crashlytics 약관은 APAC 거주 개인의 계약 상대방과 주소를 직접 명시하며, AdMob은
대한민국 지급 프로필에 적용되는 Google Asia Pacific 법인과 공식 주소를 안내한다. 같은 법인의
주소가 제품 약관과 세금 안내에서 다르므로 각 제품의 공식 문서에 표시된 주소를 그대로 기록한다.
위 표의 법인·주소와 문의 경로는 2026년 8월 23일 공식 자료에서 다시 확인했다. 위 주소는
법인·계약 주소이며 우편 개인정보 접수처로 사용하지 않는다. 개인정보 문의는 제품별
공개 이메일 대신 Google이 제공하는 웹 문의 경로로 접수한다. Firebase 문의에는 운영 Firebase
App ID를 포함하고, AdMob 문의는 계정에서 제공되는 지원 옵션을 우선 사용한다. 향후 Firebase를
Blaze 요금제로 전환하거나 Google Cloud 결제 계정을 연결하면 결제 주소에 따른 계약 상대방을
다시 확인한다.

#### Firebase 하위처리자와 변경 통지

2026년 8월 14일 기준 Firebase 하위처리자 목록에는 고객·기술 지원을 제공하는 미국 소재
Accenture, LLP와 EPAM Systems, Inc., Firebase Hosting을 지원하는 미국 소재 Fastly, Inc.,
Crashlytics·App Distribution의 인프라·서비스 지원을 담당하는 Google 계열사 Firebase, Inc.가
기재되어 있다. Google Cloud의 `Google Group Subprocessors`도 Firebase 서비스의 제한된
활동에 사용될 수 있다. Fastly는 현재 사용하는 Crashlytics가 아니라 Firebase Hosting에 대한
항목이지만 공개 목록의 전체 변경 여부를 추적하기 위해 함께 기록한다.

Firebase 데이터 처리 및 보안 약관 제11조에 따라 Google은 새 하위처리자가 고객 데이터를
처리하기 최소 30일 전에 이름, 소재지와 활동을 통지한다. 고객은 통지 후 90일 이내에 계약을
종료하는 방법으로 이의를 제기할 수 있다. 제11조는 전달 채널을 별도로 명시하지 않지만 약관은
관리 콘솔에서 Google 알림을 받을 `Notification Email Address`를 최신 상태로 유지하도록
규정한다. 이메일 통지만 전제로 하지 않고 공개 목록도 함께 점검하는 운영 절차는 다음과 같다.

1. Firebase·Google Cloud 프로젝트 소유자와 알림 이메일을 실제 수신 가능한 운영자 주소로 유지
2. [Firebase 하위처리자 목록](https://firebase.google.com/terms/subprocessors)과
   [Google Cloud 하위처리자 목록](https://cloud.google.com/terms/subprocessors)을 출시 전 및 분기 1회 확인
3. 변경 통지 수신 시 30일 안에 처리 목적·국가·공개 문서 영향을 검토하고 이 문서에 확인일 기록
4. 수용할 수 없는 변경이면 해당 Firebase 기능 비활성화 또는 약관상 계약 종료 검토

#### 데이터 리전 설정

| 서비스 | 고객의 리전 선택 | 현재 설정 | 판단 근거 |
| --- | --- | --- | --- |
| Google Sign-In | 제공되지 않음 | 선택값 없음 | OAuth 클라이언트·동의 화면에 데이터 저장 리전 설정 없음 |
| Google People API | 제공되지 않음 | 선택값 없음 | People API 활성화·OAuth scope 설정에 데이터 저장 리전 설정 없음 |
| Firebase Crashlytics | 제공되지 않음 | 선택값 없음 | Firebase 위치 문서에 Crashlytics 리전 선택 항목 없음, 프로젝트·앱 공통 리전 설정도 없음 |
| Google Mobile Ads | 제공되지 않음 | 계정 국가는 대한민국이나 데이터 리전 선택값 없음 | 지급 프로필 국가·시간대는 데이터 처리 리전 설정이 아님 |

Firebase 문서에 따르면 프로젝트 또는 앱 전체에 적용되는 전역 위치 설정은 없고, 위치를
지원하는 제품·리소스만 개별적으로 선택한다. Crashlytics의 BigQuery 내보내기 위치를 선택하더라도
내보낸 데이터셋에만 적용되며 Crashlytics 대시보드용 원본 데이터의 위치에는 영향을 주지 않는다.
따라서 현재 네 서비스에는 운영자가 선택한 데이터 리전이 없으며 대한민국 계정 설정을 국내
처리 보장으로 해석하지 않는다.

### 3.3 실제 네트워크 전송 확인

동일한 운영 후보 빌드에서 다음 상태를 각각 캡처한다.

- [ ] **출시 전 필수** — 최초 실행 및 로그인 전
- [ ] **출시 전 필수** — 필수 문서 확인 후 Google 로그인 중
- [ ] **출시 전 필수** — Google 프로필 선택 동의 전·후
- [ ] **출시 전 필수** — 맞춤형 광고 선택 동의 전·후
- [ ] **출시 전 필수** — 오류·진단 선택 동의 전·후
- [ ] **출시 전 필수** — 각 선택 동의 철회 후
- [ ] **출시 전 필수** — 로그아웃 및 회원 탈퇴 후

도메인, 요청 시점, SDK, 전송 항목, 식별자 포함 여부와 TLS 사용 여부를 기록한다. 인증 토큰,
광고 식별자와 원문 개인정보는 증적에 그대로 남기지 않고 마스킹한다.

2026년 8월 18일 자동 테스트에서 회원 탈퇴 성공 후 Google SSO 로그아웃과 로컬 토큰·미전송
행동 이벤트 삭제, 게스트 일반 추천 전환, 비맞춤형 광고 요청과 Crashlytics 명시적 기록 비활성화를
확인했다. 이 결과는 앱 호출 경계의 사전 검증이며 위 네트워크 캡처 항목을 대체하지 않는다.
운영 후보 빌드에서는 탈퇴 직후와 앱 재실행 후를 나누어 People API·개인화 API·Google Mobile
Ads·Crashlytics의 신규 전송 여부를 확인한다.

### 3.4 서비스별 데이터 흐름 분류

2026년 8월 23일 출시 후보 구현과 확인된 약관을 기준으로 다음 운영 분류를 적용한다. 처리 국가,
연락처와 Google 측 보유기간은 제공자가 공개하는 범위 안에서 별도로 갱신한다.

| 서비스 | 현재 권장 분류 | 판단 근거 | 남은 확정 사항 |
| --- | --- | --- | --- |
| Google Sign-In | 필수 외부 인증 서비스, Google 직접 처리 | 사용자가 Google과 직접 인증하고 메추리는 ID Token 검증 후 `sub`만 국내 저장. 메추리의 회원 식별 처리는 계약 체결·이행 근거 | Google 측 보유기간 |
| Google People API | 사용자 승인에 따른 선택 수집 | 별도 선택 동의와 증분 권한 후 성별·출생연도를 받아 국내 서버에 저장, 미동의 시 해당 추천만 미제공 | OAuth 처리 기간 |
| Firebase Crashlytics | 개인정보 처리위탁과 국외 이전 | 운영자 지시에 따른 장애 진단 처리. 수집·이용과 국외 처리에 별도 선택 동의, 미동의 시 기본 서비스 영향 없음 | 하위처리자 변경 영향과 보유 예외 |
| Google Mobile Ads | 운영자와 Google의 독립 개인정보처리자 구조, 허용 광고 소스의 RTB 처리 | 맞춤형 광고는 선택 동의. 비맞춤형 RTB 요청도 계정에서 허용된 Google 인증 광고 소스에 전달될 수 있으며 광고 ID·Google 사용자 ID·세션 ID는 제거되고 user agent·축약 IP 주소 등은 유지 가능 | 허용 광고 소스의 분기별 변경 점검 |

#### 처리 국가 조사 결론

2026년 8월 14일 Google 공식 자료를 확인한 결과, 네 서비스 모두 대한민국 사용자의 요청을
처리하는 고정 국가나 제품 전용 데이터센터 목록을 제공하지 않는다. 현재 공개 자료로 확인할 수
있는 범위는 다음과 같다.

| 서비스 | 공식 자료에서 확인되는 처리 범위 | 문서 적용 결론 |
| --- | --- | --- |
| Google Sign-In | Google은 전 세계에 서버를 운영하며 거주 국가 외부에서 정보를 처리할 수 있음 | `Google이 서버를 운영하는 전 세계 국가`를 공개 가능한 최대 범위로 기록 |
| Google People API | Google 계정 데이터에 동일한 Google 개인정보처리방침이 적용되며 제품별 국가 지정 없음 | Sign-In과 동일한 범위로 기록, 국내에 저장한 조회 결과의 재이전과 구분 |
| Firebase Crashlytics | Firebase 고객 데이터는 Google 또는 하위처리자가 시설을 유지하는 모든 국가에서 처리 가능 | `Google 또는 하위처리자가 시설을 운영하는 전 세계 국가`로 기록 |
| Google Mobile Ads | Google은 광고 서비스를 전 세계 데이터센터에서 운영하고 일반적으로 트래픽 발생지와 가까운 시설에서 처리 | `트래픽 발생지와 가까운 Google 데이터센터를 포함한 전 세계 국가`로 기록 |

Google 데이터센터 공개 페이지는 현재 운영 중인 시설의 국가와 개발 중인 시설을 제공한다.
그러나 이 목록은 각 제품의 실제 라우팅·저장 위치를 보증하지 않으므로 데이터센터 소재 국가
전체를 실제 이전 국가 목록으로 전재하지 않는다. Firebase 하위처리자 목록의 본사 소재지도
실제 접근·저장 국가와 동일하다고 간주하지 않는다.

따라서 공개 웹 문서만으로 제품별 실제 국가를 추가로 좁히는 조사는 종료한다.

#### 처리 국가 고지 운영 결정

개인정보 보호법 제28조의8제2항제2호는 국외 이전 동의 시 `개인정보가 이전되는 국가`를 미리
알리도록 규정한다. 같은 조 제1항제3호에 따라 계약 체결·이행에 필요한 처리위탁·보관을
처리방침에 공개할 때도 이 항목을 공개해야 한다. 개인정보 보호법 시행령 제31조제1항제4호는
해외 사업자가 국내 정보주체의 개인정보를 국외에서 직접 수집해 처리하는 경우에도 `개인정보를
처리하는 국가명`을 처리방침에 포함하도록 규정한다.

Google 공식 자료에서 확인되는 `전 세계 Google 또는 하위처리자 시설`은 가능한 처리 범위이며
제품별 고정 국가 목록은 아니다. 운영자는 Google이 공개하지 않은 처리 국가를 `미국` 등으로
추정하지 않고, `Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가`라는 공개 가능한
범위와 서비스별 고정 국가 미제공 사실을 함께 고지한다.

개인정보보호위원회는 해외 사업자의 직접 수집은 국외 이전과 구분되지만, 직접 수집 사업자도
처리 국가명을 공개해야 한다고 안내한다. 이에 따라 각 서비스의 직접 수집·국외 이전 분류가
달라져도 국가를 특정하지 못한 문제는 해소되지 않는다.

Google 개인정보처리방침, Firebase 약관·하위처리자 목록, Google 데이터센터 안내와 공식 지원
답변을 근거로 연결하고 확인일을 기록한다. Google이 제품별 국가 목록이나 리전 선택 기능을 새로
제공하면 지체 없이 처리방침의 국가 범위를 구체화한다. Google Mobile Ads의 허용 광고 소스가
변경되면 수신자 범위와 각 소스의 처리 국가 고지도 함께 갱신한다.

Google 문의에는 데이터센터 소재지가 아니라 해당 제품에서 한국 사용자 데이터가 실제 저장,
처리되거나 지원 인력이 원격 접근할 수 있는 국가를 요청한다. 개인정보보호위원회 문의 결과는
구두 안내만 기록하지 않고 가능한 경우 문서 또는 접수번호가 남는 방식으로 보관한다.

#### Google 문의안

Firebase Crashlytics는 [Firebase 개인정보 문의](https://firebase.google.com/support/privacy/dpo)에서
안내하는 [Firebase 지원](https://firebase.google.com/support/troubleshooter/contact)을 사용하고
제출할 때 운영 Firebase App ID를 포함한다. Google Sign-In과 People API는 운영 프로젝트로
로그인한 [Google Cloud 지원](https://console.cloud.google.com/support), Google Mobile Ads는
[AdMob 고객지원](https://support.google.com/admob/gethelp)을 사용한다.
무료 요금제 또는 계정 상태로 지원 요청을 제출할 수 없다면 화면과 일자를 기록하고
개인정보보호위원회 문의에 해당 제약을 함께 제시한다.

다음 영문 문의안을 서비스별로 나누어 제출한다. 대괄호 값은 제출 화면에서만 채우고 저장소에
실제 프로젝트 ID, App ID, 광고 단위 ID 또는 OAuth Client ID를 기록하지 않는다.

```text
Subject: Request for product-specific processing country information for Korean privacy disclosure

I operate an iOS application for users in South Korea and use [Google Sign-In / Google People API /
Firebase Crashlytics / Google Mobile Ads]. Korean privacy law requires the country names where
personal data is transferred or processed.

For end-user data originating from South Korea, please provide:
1. every country where this product may store or otherwise process the data;
2. every country from which Google personnel or subprocessors may remotely access the data;
3. whether the list differs between customer data and service data;
4. an official URL or notification channel that records future changes; and
5. confirmation of whether the published phrase "any country in which Google or its
   subprocessors maintain facilities" is the most specific information Google provides.

Please do not provide a general list of all Google data centers unless every listed country can
actually process this product's data. The response will be retained as compliance evidence and
used to prepare a Korean privacy notice.

Project or app identifier: [enter only in the support form]
Publisher country: South Korea
Platform: iOS
```

한 문의에 여러 제품을 묶으면 담당 부서와 계약 조건이 달라 답변이 모호해질 수 있으므로 제품별
티켓을 생성한다. 답변에서 `global infrastructure` 또는 데이터센터 링크만 제공하면 구체 국가
목록을 제공할 수 없는지와 그 사유를 한 차례 재질문한다.

#### 개인정보보호위원회 법령해석 문의안

Google이 구체 국가를 제공하지 않거나 공식 지원 경로를 제공하지 않는 경우 다음 내용을
[개인정보보호위원회 국외 이전 안내](https://www.pipc.go.kr/np/default/page.do?mCode=D060040000)에
기재된 법령해석지원센터를 통해 문의한다. 현재 공식 안내의 연락처는 `02-2100-3043`이며 제출
전 최신 연락처를 다시 확인한다.

```text
국내에서 운영하는 iOS 앱이 Google Sign-In, Google People API, Firebase Crashlytics 및
Google Mobile Ads를 사용합니다. Google 공식 약관은 개인정보가 Google 또는 하위처리자가
시설을 유지하는 모든 국가에서 처리될 수 있다고만 밝히며, 제품별 실제 국가명은 제공하지
않습니다.

개인정보 보호법 제28조의8제2항제2호 및 개인정보 보호법 시행령 제31조제1항제4호의 국가
고지와 관련하여 다음 방식이 국가명 고지 요건을 충족하는지 법령해석을 요청합니다.

1. 개인정보 처리방침에 "Google 또는 하위처리자가 시설을 운영하는 전 세계 국가"로 기재
2. Google의 최신 데이터센터 위치와 하위처리자 목록 링크를 함께 제공
3. Google이 제품별 국가를 공개하지 않는다는 조사 결과와 문의 답변을 함께 보관

위 방식이 부족하다면 개인정보처리자가 취해야 할 구체적인 고지 방법, 서비스 비활성화 필요성,
해외 사업자의 직접 수집과 국내 개인정보처리자의 국외 이전을 구분하는 기준도 안내해 주시기
바랍니다.
```

#### 문의 증적 기록

| 서비스·기관 | 문의 경로 | 제출일 | 접수번호 | 답변일 | 국가 관련 결론 | 후속 조치 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Google Sign-In | Google Cloud·OAuth 지원 | 제출 불가 확인 2026-08-14 | - | - | Cloud 기본 지원의 케이스 제품에 Google Sign-In 없음 | OAuth 검증·정책 지원의 비공개 문의 경로 추가 확인 | 공식 접수 경로 필요 |
| Google People API | Google Cloud·API 지원 | 제출 불가 확인 2026-08-14 | - | - | Cloud 기본 지원의 케이스 제품에 People API 없음 | OAuth 검증·정책 지원의 비공개 문의 경로 추가 확인 | 공식 접수 경로 필요 |
| Firebase Crashlytics | Firebase 지원 | 2026-08-14 | 접수 화면에 번호 미표시 | 2026-08-16 | 리전 선택을 지원하지 않는 글로벌 서비스. Customer Data와 Firebase Service Data 모두 Google 또는 하위처리자가 시설을 운영하는 모든 국가에서 처리될 수 있으며 고정 국가 목록은 제공하지 않음 | 포괄 범위의 국내법상 국가명 고지 적정성 검토 | 공식 답변 수신·제품 범위 확정 |
| Google Mobile Ads | AdMob 고객지원 | 비공개 문의 불가 확인 2026-08-14 | - | - | 현재 계정의 문의 옵션은 공개 커뮤니티만 제공 | 계정 승인 후 비공개 이메일 문의 제공 여부 재확인 | 공개 게시 보류 |
| 개인정보보호위원회 | 국민신문고·법령해석지원센터 | 미제출 | - | - | Firebase 답변을 먼저 확인하기로 결정 | Firebase가 구체 국가를 제공하지 않을 때 문의 필요성 재검토 | 현재 단계 보류 |

문의 제출과 답변 수신 시 이 표에는 공개 가능한 접수번호와 결론만 기록한다. 티켓 원문, 프로젝트
식별자, 계정 정보와 담당자 개인정보는 접근 통제된 별도 보관 위치에 저장한다.

2026년 8월 14일 국민신문고 민원 신청 화면까지 확인했으나 실명인증과 제출은 진행하지 않았다.
2026년 8월 16일 Firebase 공식 지원으로부터 Crashlytics는 특정 데이터 저장·처리 리전을
선택할 수 없는 글로벌 서비스라는 답변을 받았다. Customer Data와 Firebase Service Data의
국가 범위는 구분되지 않으며, 둘 다 Google 또는 하위처리자가 시설을 운영하는 모든 국가에서
처리될 수 있다. 공개 데이터센터 목록은 참고 가능한 시설 범위이고 Crashlytics의 실제 고정 처리
국가 목록으로 제공된 것은 아니다.

따라서 Crashlytics의 제품별 처리 범위 확인은 완료했지만 구체 국가명 확보는 제공자 정책상
불가능한 상태다. 현재 운영 기준은 `Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가`와
고정 국가 미제공 사실을 함께 투명하게 고지하는 것이다. 국민신문고 문의는 현재 단계에서 계속
보류하며 Google의 공개 범위가 변경되면 고지를 갱신한다.

#### Google Sign-In

- [x] **출시 전 필수** — Google SDK가 기기에서 직접 수집하는 항목 확인
- [x] **출시 전 필수** — ID Token이 앱과 국내 Backend 외의 대상에게 재전송되는지 확인
- [x] **출시 전 필수** — Backend가 검증된 `sub` 외의 Google 계정 정보를 저장하지 않는지 코드 기준 확인
- [x] **출시 전 필수** — Google의 직접 처리와 메추리의 개인정보 수집 흐름을 문서에서 구분
- [x] **필수 아님** — Google Cloud 기본 지원에서 Google Sign-In 케이스를 접수할 수 없음을 확인
- [ ] **필수 아님** — OAuth 검증·정책 지원의 비공개 문의 경로 확보 및 문의 제출

2026년 8월 14일 운영 잠금 파일과 설치된 SDK의 개인정보 매니페스트를 대조했다. iOS 운영
빌드에는 `google_sign_in` 7.2.0, `google_sign_in_ios` 6.3.0과 네이티브
`GoogleSignIn` 9.1.0이 포함된다. `GoogleSignIn` 9.1.0의 `PrivacyInfo.xcprivacy`는 다음
항목을 SDK가 기기 밖으로 전송할 수 있는 수집 데이터로 선언한다.

| Apple 개인정보 유형 | 연결 여부 | 목적 | 추적 여부 |
| --- | --- | --- | --- |
| 이름 | 사용자 연결 | 앱 기능 | 아니요 |
| 이메일 주소 | 사용자 연결 | 앱 기능 | 아니요 |
| 전화번호 | 사용자 연결 | 앱 기능 | 아니요 |
| 기타 데이터 유형 | 사용자 연결 | 앱 기능, 분석 | 아니요 |
| 대략적 위치 | 사용자 연결 | 앱 기능 | 아니요 |
| 사용자 ID | 사용자 연결 | 앱 기능, 분석 | 아니요 |
| 기기 ID | 사용자 연결 | 분석 | 아니요 |
| 기타 사용 데이터 | 사용자 연결 | 분석 | 아니요 |

SDK는 UserDefaults 접근 사유 `CA92.1`도 선언하며 추적 도메인은 선언하지 않는다. 이 표는
Google이 SDK 전체 사용 시나리오를 대상으로 작성한 매니페스트의 최대 범위이며 모든 항목이
메추리의 로그인 한 번마다 반드시 전송된다는 의미는 아니다.

메추리의 기본 로그인 호출은 추가 scope 없이 실행된다. Flutter 플러그인은 Google 계정 ID,
이메일, 표시 이름, 프로필 사진 URL과 ID Token을 앱에 반환할 수 있다. 현재 앱은 이 중 계정 ID,
이메일, 표시 이름과 ID Token을 메모리의 인증 결과로 구성하지만 Backend 요청에는 ID Token만
전달하고, Backend는 검증된 `sub`만 회원 식별자로 저장한다. 전화번호와 위치 권한을 요청하는
앱 코드는 없으며 Google Sign-In 결과의 전화번호·대략적 위치·기기 ID·사용 데이터도 앱이
직접 읽거나 저장하지 않는다. 따라서 전화번호 이하 항목은 SDK 매니페스트상 Google 직접 처리
가능 범위로 유지하되 메추리 수집 항목으로 단정하지 않는다.

확인 근거는 잠금 파일, 설치된 `GoogleSignIn` 개인정보 매니페스트,
[Google OAuth scope 목록](https://developers.google.com/identity/protocols/oauth2/scopes)과
[Google OpenID Connect ID Token 명세](https://developers.google.com/identity/openid-connect/reference)다.
SDK 버전 변경 시 매니페스트의 수집 유형·목적·추적 선언을 다시 비교한다.

#### ID Token 전달 경로

2026년 8월 14일 앱과 Backend의 로그인·가입 경로 및 `google-api-client` 2.8.1의 검증 방식을
코드 기준으로 확인했다.

1. Google Sign-In SDK가 Google에서 ID Token을 발급받아 앱에 반환
2. 앱이 ID Token, 앱 생성 기기 ID와 플랫폼만 메추리 Backend의
   `/api/auth/sso/google/login` 또는 `/api/auth/sso/google/signup` 요청 본문으로 전송
3. Backend가 `GoogleIdTokenVerifier.verify(String)`로 토큰을 파싱하고 Google 공개키를
   내려받아 서명, 발급자, 대상, 발급·만료 시각을 로컬에서 검증
4. 검증된 payload에서 변경되지 않는 `sub`만 추출해 회원 식별자로 사용

`GoogleIdTokenVerifier`의 외부 HTTP 요청은 캐시가 없거나 만료에 가까울 때 Google 공개 인증서
엔드포인트에서 공개키를 내려받는 요청이다. ID Token 원문을 `tokeninfo`나 다른 Google 검증
엔드포인트에 업로드하지 않는다. Backend 코드에도 ID Token을 외부 API로 다시 보내거나 데이터베이스,
캐시 또는 파일에 저장하는 경로가 없다.

앱의 `IoApiClient`는 요청 본문을 별도 로깅하지 않고, Backend의 `ApiAccessLogFilter`도 HTTP
메서드, URI, 상태, 처리 시간, 클라이언트 IP와 User-Agent만 기록한다. 인증 실패 로그와 예외
메시지에도 토큰 원문을 포함하지 않는다. 따라서 현재 애플리케이션 코드 기준 ID Token의 수신자는
Google Sign-In SDK와 메추리 Backend로 제한되며 그 밖의 사업자에 대한 재전송은 없다.

이 결론은 저장소의 애플리케이션 코드 범위다. 출시 전 네트워크 캡처에서는 Release 빌드의
`API_BASE_URL`이 운영 Backend의 HTTPS 주소인지, 리버스 프록시·WAF·APM이 요청 본문을 저장하지
않는지 별도로 확인한다. 해당 운영 인프라 확인은 제3.3절 네트워크 전송 점검에 포함하며, 현재
Backend의 로컬 공개키 검증 결론을 변경하지 않는다.

확인 근거는 [Google 서버 측 ID Token 검증 안내](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token)와
[GoogleIdTokenVerifier 문서](https://docs.cloud.google.com/java/docs/reference/google-api-client/latest/com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier)다.

#### Google People API

- [x] **출시 전 필수** — 요청 OAuth scope가 성별과 생일 조회에 필요한 최소 범위인지 확인
- [x] **출시 전 필수** — 성별·출생연도 외 응답 필드의 저장·로그 기록 여부 확인
- [x] **출시 전 필수** — OAuth 요청 과정에서 Google이 처리하는 토큰·계정 식별 정보 확인
- [x] **출시 전 필수** — 조회 결과가 국내 서버 외의 사업자에게 다시 전달되지 않는지 코드 기준 확인
- [x] **출시 전 필수** — 성별·생일 scope의 민감·제한 범위 분류와 별도 심사 필요 여부 확인
- [ ] **출시 전 필수** — 운영 OAuth 브랜드 검증 완료 및 게시 상태 확인
- [x] **필수 아님** — Google Cloud 기본 지원에서 People API 케이스를 접수할 수 없음을 확인
- [ ] **필수 아님** — OAuth 검증·정책 지원의 비공개 문의 경로 확보 및 문의 제출

2026년 8월 14일 코드, 테스트와 운영 Google Cloud 프로젝트의 기존 확인 기록을 기준으로
다음과 같이 확정했다.

| 확인 항목 | 결론 | 근거 |
| --- | --- | --- |
| 요청 scope | `user.gender.read`, `user.birthday.read`만 요청 | 성별과 생일을 각각 읽는 전용 읽기 scope이며 연락처·이메일·주소 등의 넓은 scope 미사용 |
| API 필드 제한 | `personFields=birthdays,genders` | People API가 요구하는 FieldMask를 두 필드로 제한 |
| 데이터 소스 제한 | `sources=READ_SOURCE_TYPE_PROFILE` | 연락처 소스를 제외하고 현재 Google 계정 프로필만 조회 |
| 국내 저장값 | `M`·`F` 성별 코드와 양수 출생연도 | 미설정·사용자 정의 성별, 연도 없는 생일과 그 밖의 응답 필드 미저장 |
| 로그 | 응답 본문·OAuth Access Token 원문 미기록 | `HttpClient` 요청과 변환 과정에 본문·헤더 로깅 없음 |

`user.birthday.read`는 Google 설명상 정확한 생년월일을 볼 수 있는 권한이다. People API는
생일의 연도만 선택하는 하위 FieldMask를 제공하지 않으므로 응답에 월·일이 포함될 수 있다.
앱은 전체 응답을 메모리에서 일시적으로 디코딩하지만 `GoogleProfileData` 변환 시 양수 연도만
남기며 월·일, metadata와 그 밖의 필드는 모델·Backend 요청·로그에 포함하지 않는다. 따라서
저장 범위는 출생연도지만 일시 처리 범위에는 Google이 반환한 생년월일이 포함된다.

OAuth 승인 시 Google은 OAuth 클라이언트 ID, 요청 scope, 선택한 Google 계정·사용자 식별 정보,
승인 결과와 요청 과정의 기기·네트워크 정보를 처리할 수 있다. 승인 후 SDK가 발급한 OAuth
Access Token은 앱 메모리에서 People API의 `Authorization: Bearer` 헤더에만 사용한다. 앱은
Access Token을 메추리 Backend, 데이터베이스, 보안 저장소나 로그에 전달하지 않는다. People API는
Access Token, `people/me`, FieldMask와 소스 조건을 받아 Google 계정의 성별·생일을 반환한다.

운영 콘솔의 기존 확인에서는 두 scope가 민감하거나 제한된 범위로 분류되지 않아 민감 scope
데이터 액세스 심사와 보안평가는 필요하지 않은 것으로 확인됐다. 이는 OAuth 앱 자체의 브랜드
검증을 면제하지 않는다. 2026년 8월 14일 재확인 시 Google 계정 패스키 본인 확인이 필요해
운영 프로젝트의 현재 브랜드 검증·게시 상태를 확인하지 못했다. 공개 출시 전 Google Auth
Platform의 Branding 상태가 검증·게시됐는지 확인하며, 완료 전에는 People API 선택 기능을
운영 빌드에서 활성화하지 않는다.

확인 근거는 [People API people.get](https://developers.google.com/people/api/rest/v1/people/get),
[Google OAuth scope 목록](https://developers.google.com/identity/protocols/oauth2/scopes)과
[민감 scope 검증 안내](https://developers.google.com/identity/protocols/oauth2/production-readiness/sensitive-scope-verification)다.

#### Firebase Crashlytics

- [x] **출시 전 필수** — Crashlytics Installation UUID, Firebase Installation ID와 세션 ID 처리 확인
- [x] **출시 전 필수** — 충돌 스택, 예외 메시지, 앱·OS·기기 정보 처리 확인
- [x] **출시 전 필수** — 선택 동의 전에 수집이 비활성화되는지 코드·네이티브 설정 확인
- [x] **출시 전 필수** — 철회·로그아웃·탈퇴 시 명시적 오류 기록 차단과 미전송 보고서 삭제 확인
- [ ] **출시 전 필수** — 운영 후보 빌드에서 동의 전·철회 후 신규 네트워크 전송 중단 확인
- [x] **출시 전 필수** — Google 안내 기준 90일 보존 후 삭제 절차와 예외 확인
- [x] **출시 전 필수** — 공식 약관에서 Google 또는 하위처리자 시설이 있는 전 세계 국가를 공개 범위로 확인
- [x] **필수 아님** — Firebase 지원에 구체 처리 국가 문의안 제출
- [x] **필수 아님** — Firebase 답변에서 리전 선택 불가와 고정 국가 목록 미제공 결론 기록

2026년 8월 14일 iOS 출시 코드, SDK 잠금 파일과 Firebase 공식 개인정보·수집 제어 문서를
기준으로 다음과 같이 확정했다.

| 확인 항목 | 처리 범위·통제 | 근거 |
| --- | --- | --- |
| 설치·세션 식별자 | Crashlytics Installation UUID, Firebase Installation ID와 무작위 Firebase 세션 ID 처리 | Firebase 공식 Crashlytics 수집 항목, `FirebaseInstallations`·`FirebaseSessions` 전이 의존성 |
| 충돌 자료 | 충돌 시각, stack trace·실행 중 thread frame, 예외 메시지, 앱 bundle ID·버전 | Firebase 공식 수집 예시와 전역 fatal·명시적 non-fatal 기록 코드 |
| 기기·실행 환경 | OS 이름·버전, 탈옥 여부, 기기 모델, CPU 구조, RAM·디스크 공간 | Firebase 공식 수집 예시 |
| 앱 추가값 | `environment=dev` 또는 `prod` custom key만 설정 | 회원 ID·이메일·검색어·인증 토큰 custom key 미설정 |
| 최초 기본값 | iOS `Info.plist`에서 자동 수집 `false` | `FirebaseCrashlyticsCollectionEnabled=false` |
| 런타임 기록 | 서버의 오류·진단 선택 동의가 참일 때만 fatal·non-fatal 기록 | 전역 오류 처리기와 `recordNonFatalError()`의 동의 상태 검사 |
| 철회·세션 종료 | 수집 override를 `false`로 변경하고 미전송 보고서 삭제 | 선택 동의 서비스의 철회·로그아웃·탈퇴 초기화와 Crashlytics handler |

다음 문단은 이전 자동 수집 구현의 검증 이력이다. 2026-10-25 실기기에서 철회 후 재전송 실패를
확인했으며 현재 수동 전송 변경과 남은 검증은 [스토어 신고 점검표](store-data-disclosure.md)의
동일 날짜 기록을 기준으로 한다.

2026년 8월 16일 SDK 호출 경계를 분리한 단위 테스트로 동의 시 `미전송 보고서 삭제 → 수집
활성화`, 미동의·철회 시 `수집 비활성화 → 미전송 보고서 삭제` 순서를 검증했다. 전체 정적 분석과
Flutter 테스트도 통과했다. 앱 코드에서 설정하는 Crashlytics custom key는 `environment` 하나이며,
사용자 식별자 설정은 확인되지 않았다.

Crashlytics 런타임 override는 다음 앱 실행에도 유지되며, 공식 문서상 `false` 변경은 다음 실행부터
적용된다. 또한 수집 비활성화 중 발생한 충돌 정보도 기기에 보관됐다가 나중에 활성화하면 전송될
수 있다. 이를 줄이기 위해 앱은 활성화 직전 미전송 보고서를 삭제해 미동의 기간 자료의 사후 전송을
막고, 비활성화할 때도 기존 미전송 보고서를 삭제한다. Dart fatal·non-fatal 기록은 현재 메모리의
동의 상태를 먼저 검사하므로 철회 직후부터 호출하지 않는다. 네이티브 SDK의 같은 실행 내 전송
중단 여부는 코드만으로 단정하지 않고 운영 후보 빌드 네트워크 캡처를 별도 출시 필수 항목으로
유지한다.

Firebase는 crash stack trace, 추출된 minidump 데이터와 관련 식별자를 90일간 보관한 뒤 live 및
backup 시스템에서 제거 절차를 시작한다고 안내한다. NDK minidump 원본은 세션 처리 중에만
일시 보관하고 이후 폐기한다. 현재 iOS Flutter 앱은 NDK minidump 대상이 아니지만 공식 예외 범위를
보존 기준에 함께 기록한다. 90일은 삭제 완료 시점이 아니라 제거 절차 시작 전 기간이며 앱에서
서버 보존기간을 더 짧게 설정하거나 회원별 기존 보고서를 즉시 삭제하는 API는 확인되지 않았다.

확인 근거는 [Firebase 개인정보 및 보안 안내](https://firebase.google.com/support/privacy/)와
[Flutter Crashlytics 선택 수집 설정](https://firebase.google.com/docs/crashlytics/flutter/customize-crash-reports)이다.

#### Google Mobile Ads

- [x] **출시 전 필수** — IP 주소, 사용자 상호작용, 진단 정보와 기기·계정 식별자 처리 확인
- [x] **출시 전 필수** — iOS IDFA 사용 조건 확인
- [x] **출시 전 필수** — 비맞춤형·제한 광고에서도 계속 전송되는 항목 확인
- [x] **출시 전 필수** — 맞춤형 광고 동의 철회 후 준비 광고 폐기와 신규 요청 설정 확인
- [x] **출시 전 필수** — AdMob 기본 광고 기능에 적용되는 Google의 독립 개인정보처리자 계약 자료 확인
- [x] **출시 전 필수** — 맞춤형 광고는 선택 동의, 비맞춤형 광고 정보는 Google 직접 처리로 분류하고 처리방침 고지
- [x] **출시 전 필수** — 광고 수신자를 Google Asia Pacific Pte. Ltd.와 요청 시점에 계정에서 허용된 Google 인증 광고 소스로 확정
- [x] **출시 전 필수** — AdMob 계정의 신규 Google 인증 광고 소스 자동 허용 해제
- [ ] **필수 아님** — 미디에이션 사업자별 동일 항목 별도 확인(현재 미디에이션 미사용, 도입 시 필수로 전환)
- [x] **필수 아님** — 현재 AdMob 고객지원이 공개 커뮤니티만 제공함을 확인
- [ ] **필수 아님** — AdMob 계정 승인 후 비공개 문의 경로 재확인 및 문의 제출

2026년 8월 16일 iOS 출시 코드, Google Mobile Ads SDK 13.3.0과 Google 공식 공개 자료를
기준으로 다음과 같이 확정했다.

| 확인 항목 | 처리 범위·현재 통제 | 근거 |
| --- | --- | --- |
| 자동 처리 데이터 | IP 주소와 이를 이용한 대략적 위치, 앱 실행·탭·광고·동영상 조회 등 상호작용, crash log·실행 시간·hang rate·에너지 사용량 등 진단·성능 정보 | Google Mobile Ads iOS 데이터 공개 |
| 식별자·광고 데이터 | IDFA 또는 앱·개발자 범위 기기 식별자, Publisher first-party ID, 노출 광고 정보 | Google Mobile Ads iOS 데이터 공개와 iOS 개인정보 전략 |
| 앱 전달 계정 정보 | Ad request에 회원 UUID, Google 계정 ID, 이메일, 성별·출생연도 또는 검색어를 추가하지 않음 | `AdRequest` 생성 코드와 광고 widget·service |
| 광고 요청 모드 | 맞춤형 광고 선택 동의가 없으면 모든 배너·전면 광고 요청에 `nonPersonalizedAds: true` 지정 | `PersonalDataProcessingConsentService.createAdRequest()` |
| 철회 시 준비 광고 | 배너·전면 광고 listener가 동의 변경을 구독해 요청 revision을 증가시키고 준비·로딩 중 광고를 폐기한 뒤 새 설정으로 재요청 | `AdBannerView`, `InterstitialAdService` |
| IDFA | 운영 앱은 ATT 권한을 요청하지 않고 `NSUserTrackingUsageDescription`도 선언하지 않으므로 IDFA 사용 조건 미충족 | `Info.plist`, `AppDelegate`, Google iOS 개인정보 전략 |
| 앱의 IDFA 직접 조회 | 맞춤형 광고 동의 직후 debug assert 경로에서 ATT 상태와 식별자 확인용으로만 호출, release 빌드에서 호출 제거 | `PersonalDataProcessingConsentService`, `AdvertisingIdentifierService` |
| 미디에이션 | Google Mobile Ads·UMP 외 제3자 광고 SDK와 adapter 없음 | iOS `Podfile.lock`, 광고 소스 콘솔 점검 결과 |
| 광고 소스 수신 범위 | Google Asia Pacific Pte. Ltd.와 광고 요청 시점에 AdMob 계정에서 허용된 Google 인증 광고 소스. Authorized Buyers, 광고 네트워크, DSP와 trading desk 등 포함 가능 | AdMob 광고 소스 설정과 Authorized Buyers 안내 |
| 광고 소스 계정 설정 | 2026-08-25 기준 약 53,073개 허용·0개 차단, `Google 인증 신규 광고 소스를 자동으로 허용` 해제 | AdMob `차단 관리 → 광고 소스` 확인 및 변경 후 새로고침 검증 |

현재 구현의 `nonPersonalizedAds: true`는 비맞춤형 광고 요청이며 제한 광고 요청이 아니다.
비맞춤형 광고는 과거 행동을 광고 선택에 사용하지 않지만 빈도 제한과 집계 보고를 위해 cookie 또는
모바일 광고 식별자를 계속 사용할 수 있다. Google이 제3자 RTB bidder에게 비맞춤형 bid request를
보내는 경우 광고 ID·Google user ID·session ID는 제거하지만 user agent와 축약 IP 주소 등 문맥·
부정행위 방지 신호는 계속 전달될 수 있다.

제한 광고도 개인정보의 맞춤형 광고 수집·공유·사용과 로컬 식별자가 필요한 기능을 중단할 뿐,
광고 전송을 위한 IP 주소와 광고 creative 전송·기기 cache를 제거하지 않는다. Programmatic limited
ads를 사용하면 부정 트래픽 탐지용 local storage를 사용할 수 있다. 현재 앱에는 제한 광고 signal,
Google 인증 CMP 또는 UMP 동의 화면을 호출하는 코드가 없으므로 비동의 사용자를 제한 광고로
처리한다고 표현하지 않는다. 현재 출시 대상은 대한민국뿐이며 EEA·영국·스위스로 확장하기 전에는
Google 인증 CMP와 vendor·purpose 동의를 구현해야 한다.

IDFA는 ATT 승인을 받은 뒤 광고를 로드할 때만 SDK 요청에 사용할 수 있다. 현재 앱은 ATT를
요청하지 않으므로 맞춤형 광고 선택 동의가 있어도 IDFA 기반 추적을 활성화하지 않는다. 다만
Google Mobile Ads SDK 10.14.0 이상에서 기본 활성화되는 Publisher first-party ID와 IDFV 등
앱·개발자 범위 식별자는 처리될 수 있다. 따라서 현재 상태를 `기기 식별자 미수집` 또는
`추적과 무관한 광고 SDK`로 신고하지 않는다. 향후 IDFA를 사용하려면 ATT 설명 문구·요청 흐름,
승인 완료 후 광고 로드, 앱 선택 동의와 ATT의 이중 조건 및 App Store 추적 신고를 함께 구현한다.

Google은 AdMob을 Controller Services에 포함하고 기본 광고 기능에서 게시자와 Google이 각각
개인정보 처리 목적·방법을 결정하는 독립 개인정보처리자라고 설명한다. 광고 수신자는 Google Asia
Pacific Pte. Ltd.와 광고 요청 시점에 AdMob 계정에서 허용된 Google 인증 광고 소스로 확정한다.
Google 인증 광고 소스에는 Authorized Buyers, 광고 네트워크, DSP와 trading desk 등이 포함될 수
있다. 현재 허용 목록은 고정된 외부 공개 명단이 아니므로 계정 목록을 운영 원본으로 사용한다.
신규 광고 소스 자동 허용은 해제하고, 신규 소스를 허용하기 전에 수신자 범위·처리방침·스토어
신고 영향을 검토한다. 출시 전과 분기 1회 허용 수와 자동 허용 상태를 재확인한다.

확인 근거는 [Google Mobile Ads iOS 데이터 공개](https://developers.google.com/admob/ios/privacy/data-disclosure),
[iOS 개인정보 전략](https://developers.google.com/admob/ios/privacy/strategies),
[광고 제공 모드](https://developers.google.com/admob/ios/privacy/ad-serving-modes),
[비맞춤형 광고](https://support.google.com/admob/answer/7676680),
[제한 광고](https://support.google.com/admob/answer/10105530),
[비맞춤형 RTB 요청](https://support.google.com/admob/answer/10833943),
[Authorized Buyers 개요](https://support.google.com/authorizedbuyers/answer/6138000)와
[Google의 개인정보처리자 역할](https://support.google.com/admob/answer/7666366)이다.

Android 광고 ID와 Google Play Data Safety 점검은 현재 출시 범위에서 제외한다. Android
출시를 결정하면 SDK, 매니페스트와 스토어 신고 항목을 처음부터 다시 확인한다.

### 3.5 국외 이전 고지 항목 확정

국외 이전에 해당한다고 판단한 서비스마다 다음 표를 완성한다.

| 항목 | 확정 내용 | 증적 |
| --- | --- | --- |
| 이전되는 개인정보 | `[확정 필요]` | SDK 문서·네트워크 캡처 |
| 이전 국가 | `Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가`. 서비스별 고정 국가·제품 전용 데이터센터 목록 미제공 사실 병기 | Google 공식 자료·Firebase 지원 답변·확인일 |
| 이전 시점과 방법 | `[확정 필요]` | 코드·네트워크 캡처 |
| 이전받는 자와 연락처 | 서비스별 계약 상대방의 법인명·공식 주소와 Google 제공 웹 문의 경로 확정. 제3.2절 표 참조 | 적용 약관·사업자 정책, 2026-08-23 확인 |
| 이용 목적 | `[확정 필요]` | 제품 문서·계약 |
| 보유·이용 기간 | `[확정 필요]` | 제품별 보존 정책 |
| 이전 거부 방법 | `[확정 필요]` | 앱 동의·설정 화면 |
| 거부에 따른 영향 | `[확정 필요]` | 기능별 동작 테스트 |
| 법적 근거 | `[전문 검토 필요]` | 검토 기록 |

공식 자료가 제품별 고정 국가를 제공하지 않는다는 조사 근거 없이 여러 국가에서 처리될 수 있다는
문구만 사용하지 않는다. Google 공식 자료와 Firebase 지원 답변을 연결하고 확인일을 기록하며,
제공자가 더 구체적인 범위를 공개하면 즉시 갱신한다.

#### 미확정 정보와 완료 기준

| 우선순위 | 미확정 정보 | 확인 방법 | 완료 기준 |
| --- | --- | --- | --- |
| 완료 | 서비스별 처리 국가 공개 범위 | 공식 자료와 Firebase 지원 답변에 따라 Google·해당 서비스 하위처리자 시설 운영 국가와 고정 국가 미제공 사실을 함께 기록 | 처리방침·인벤토리·체크리스트에 동일 표현 반영, 제공자 공개 범위 변경 시 갱신 |
| 완료 | 서비스별 처리 근거와 선택 동의 범위 | Sign-In 필수 인증, People API·맞춤형 광고 선택 수집, Crashlytics 처리위탁·국외 이전, 비맞춤형 광고 Google 직접 처리로 구분 | 동의 정책·처리방침·인벤토리에 동일 기준 반영 |
| 완료 | Google Mobile Ads 승인된 구매자 전달 범위 | 2026-08-25 AdMob 광고 소스 설정과 비맞춤형 RTB 공식 안내 확인 | Google Asia Pacific Pte. Ltd.와 요청 시점에 계정에서 허용된 Google 인증 광고 소스로 고지, 신규 자동 허용 해제, 분기별 점검 |
| 완료 | 제품별 Google 측 보유·삭제 기간과 예외 | 공개된 최대기간이 있으면 숫자로 기록하고, 없으면 계정 연결·권한·처리 목적과 Google 정책에 따른 삭제 기준 기록. AdMob 보고서 기간과 전체 광고 데이터 기간을 구분 | Sign-In·People API는 계정·권한 기준, Crashlytics는 90일 후 제거 절차 시작, AdMob은 단일 최대기간 미공개와 보고서별 90일·2,555일로 문서 통일 |
| 완료 | 이전받는 자의 개인정보 문의 연락처 | 서비스별 적용 약관에서 계약 법인·주소를 확인하고 제품별 공식 웹 문의 경로 사용 | Sign-In·People API는 Google LLC와 Google 개인정보 문의, Crashlytics는 Google Asia Pacific Pte. Ltd.와 Firebase 데이터 보호 문의, AdMob은 같은 법인과 AdMob·Google 문의 경로로 문서 통일 |
| P2 | 동의 상태별 실제 전송 항목 | 운영 후보 iOS 빌드 네트워크 캡처 | 최초 실행·동의 전후·철회·로그아웃·탈퇴 상태별 마스킹 증적 확보 |

### 3.6 대외 문서와 콘솔 신고 반영

- [x] **출시 전 필수** — `privacy-policy-draft.md`의 현재 권장 처리 분류 표 갱신
- [x] **출시 전 필수** — `privacy-policy-draft.md`의 국외 처리 흐름과 미확정 항목 갱신
- [x] **출시 전 필수** — `data-inventory.md`의 현재 권장 분류와 미확정 항목 갱신
- [x] **출시 전 필수** — `consent-policy.md`의 동의 근거와 철회 동작 갱신
- [ ] **출시 전 필수** — App Store App Privacy 신고 갱신
- [ ] **필수 아님** — Google Play Data Safety 신고 갱신(Android 출시 범위 제외)
- [ ] **출시 전 필수** — 앱 동의 화면과 설정 화면 문구 갱신
- [ ] **출시 전 필수** — 게시본과 콘솔 신고를 출시 빌드로 최종 대조

## 4. 서비스별 조사 기록

| 서비스 | 담당자 | 확인일 | 약관·SDK 버전 | 법적 분류 | 처리 국가 | 보유기간 | 상태 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Google Sign-In | 강동준 | 2026-08-23 | SDK 버전은 제2절 참조 | 필수 외부 인증 서비스·Google 직접 처리 | Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가, 고정 국가 미제공 | Google 계정 연결·인증 목적 달성 시까지. 연결 해제 시 향후 접근 중단, 인증·보안 기록은 Google 정책상 예외 가능. 앱·서버 토큰 원문 미보관 | 처리 국가·보유 기준·법적 분류·Google LLC 및 공식 웹 문의 경로 확정 |
| Google People API | 강동준 | 2026-08-23 | REST API·OAuth 정책, 확인일 기준 | 사용자 승인에 따른 선택 수집 | Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가, 고정 국가 미제공 | 권한 철회 시 신규 조회 중단. Google 계정 원본은 이용자의 변경·삭제와 Google 정책 적용, 국내 저장값은 철회·탈퇴 시 삭제 | 처리 국가·보유 기준·법적 분류·Google LLC 및 공식 웹 문의 경로 확정, OAuth 브랜드 검증 필요 |
| Firebase Crashlytics | 강동준 | 2026-08-23 | SDK 버전은 제2절 참조 | 선택 동의에 따른 개인정보 처리위탁·국외 이전 | Google 또는 해당 서비스 하위처리자가 시설을 운영하는 국가, 리전 선택·고정 국가 목록 미제공 | Google 안내 기준 90일 보관 후 live·backup 시스템 제거 절차 시작 | 처리 국가·보유 기준·법적 분류·Google Asia Pacific Pte. Ltd. 및 공식 웹 문의 경로 확정 |
| Google Mobile Ads | 강동준 | 2026-08-25 | SDK 버전은 제2절 참조 | 운영자·Google의 독립 개인정보처리자, 맞춤형 광고 선택 동의, 비맞춤형 요청도 허용 광고 소스에 전달 가능 | Google, 하위처리자 또는 계정에서 허용된 Google 인증 광고 소스가 시설을 운영하는 국가. Google은 일반적으로 트래픽 발생지와 가까운 데이터센터에서 처리하며 고정 국가 미제공 | 전체 광고 처리 데이터의 단일 최대기간 미공개. User Activity 보고서 90일, Ads Activity·Cohort·Privacy & Messaging 보고서 2,555일. 보안·부정행위 방지·정산·법적 의무 자료는 Google 정책상 예외 가능 | Google Asia Pacific Pte. Ltd. 및 요청 시점의 허용 광고 소스로 수신 범위 확정, 약 53,073개 허용·신규 자동 허용 해제, 분기별 점검 |

조사 자료에는 확인일을 반드시 기록한다. SDK, 약관과 사업자 정책이 변경되면 출시 전 다시
확인한다.

## 5. 참고 자료

- [개인정보 보호법 제28조의8 개인정보의 국외 이전](https://www.law.go.kr/lsLinkCommonInfo.do?chrClsCd=010202&lsJoLnkSeq=1029334953)
- [개인정보보호위원회 국외 이전 설명](https://pipc.go.kr/np/cop/bbs/selectBoardArticle.do?bbsId=BS292&mCode=C050010000&nttId=10972)
- [개인정보보호위원회 국외 이전 제도 안내](https://www.pipc.go.kr/np/default/page.do?mCode=D060040000)
- [개인정보 보호법 시행령 제31조](https://www.law.go.kr/법령/개인정보보호법시행령)
- [Google APIs 이용약관](https://developers.google.com/terms)
- [Firebase 개인정보 및 보안 안내](https://firebase.google.com/support/privacy/)
- [Firebase 서비스 이용약관](https://firebase.google.com/terms/)
- [Firebase Crashlytics 이용약관](https://firebase.google.com/terms/crashlytics)
- [Firebase Crashlytics 선택 수집 설정](https://firebase.google.com/docs/crashlytics/flutter/customize-crash-reports)
- [Google Mobile Ads iOS 데이터 공개 안내](https://developers.google.com/admob/ios/privacy/data-disclosure)
- [Google 개인정보처리방침의 데이터 이전 안내](https://policies.google.com/privacy#infosecurity)
- [Google 계정과 연결된 앱 관리](https://support.google.com/accounts/answer/13533235)
- [Google 계정 데이터 공유 안내](https://support.google.com/accounts/answer/14013600)
- [Firebase 데이터 처리 및 보안 약관](https://firebase.google.com/terms/data-processing-terms/)
- [Firebase 하위처리자 목록](https://firebase.google.com/terms/subprocessors)
- [Google 광고 서비스의 국제 데이터 이전 안내](https://business.safety.google/adsdatatransfers/)
- [Google 데이터센터 위치](https://datacenters.google/locations/)
- [Google 광고 개인정보 역할 안내](https://support.google.com/admob/answer/7666366)
- [AdMob 보고서 데이터 보존기간](https://support.google.com/admob/answer/16585829)
- [Google Cloud 계약 법인 안내](https://cloud.google.com/terms/google-entity)
- [AdMob Google Asia Pacific 계약 법인 안내](https://support.google.com/admob/answer/4385995)
