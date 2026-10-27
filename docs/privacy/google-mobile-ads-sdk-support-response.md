# Google Mobile Ads SDK 추적 신고 지원 답변

- 확인일: 2026-10-27 (사용자가 대화에 제공한 회신 기준, 발송일 추정 아님)
- 답변: Google Mobile Ads SDK / Sellside Support, Vamshi
- 최초 문의: 2026-10-25 공식 SDK 지원 양식 전송, SDK 13.3.0 구성과 빌드 5 통합 Privacy Report 첨부
- 사례 번호: 이번 제공 본문에 미기재
- 상태: 구성별 Device ID 추적 질문에 대한 기술 답변 수신. App Store Connect 공개·심사 승인과 구분

## 적용 구성

Google Mobile Ads iOS 13.3.0, ATT 미요청·미승인, Publisher first-party ID 활성화,
추가 미디에이션 SDK 없음, 앱 회원 ID 등 공통 계정 식별자를 광고 SDK에 전달하지 않는 구성.
문의에는 자체 광고 동의 OFF의 NPA 요청과 ON의 일반 요청을 모두 기재했다.
2026-10-27 소스·Podfile.lock 재검토에서도 ATT 요청과 purpose string은 없고 SDK 버전은 13.3.0이다.
AppDelegate의 ATT 상태·광고 식별자 디버그 조회 경로는 권한 요청 경로와 구분하며
Release에서 앱 코드가 이 디버그 조회를 호출하는 흐름은 없다.
향후 ATT·SDK·광고 소스·식별자 전달 변경 시 재검토한다.

## 회신 요약

| 질문 | 지원팀 답변 |
| --- | --- |
| ATT 미승인 상태의 타사 데이터 결합 | 문의한 구성에서 SDK는 수집 식별자를 다른 회사의 앱·웹·오프라인 데이터와 맞춤 광고 목적으로 결합하지 않음. Publisher first-party ID는 자체 앱 범위에서 사용하며 타사 앱 활동 연결에 사용하지 않음 |
| 정적 매니페스트의 tracking=true | 런타임 옵션에 따라 파일 내용이 바뀌는 선언이 아니며 SDK 바이너리의 잠재 기능을 포함한다는 설명. 서명된 SDK 매니페스트는 변경하지 말 것을 안내 |
| App Store Connect Device ID 추적 | 현재 비추적 런타임 구성에서는 추적을 No로 신고 가능하다고 명시. 정적 선언 차이는 심사 Notes에 설명 권장 |
| Device ID 이용 목적 | ATT 미승인이어도 빈도 제한·무효 트래픽 탐지·부정행위 방지 등 식별자 처리 가능. first-party ID의 자체 앱 광고·마케팅 목적도 가능하다고 안내 |
| 향후 ATT 도입 | purpose string 추가, ATT 결과 완료 후 SDK 초기화·광고 로드를 진행하도록 권장 |

## 신고 판단과 경계

현재 설정의 Device ID 추적 사용은 **No 유지 근거 확보**로 기록한다. 식별자 수집 자체가 없거나
모든 데이터가 익명이라는 뜻이 아니므로 Device ID 수집 Yes·사용자 연결 Yes는 유지한다.
기존 목적 후보인 App Functionality, Analytics, Third-Party Advertising,
Developer's Advertising or Marketing은 앱 자체 처리·SDK 선언·실제 사용을 함께 대조한다.
이번 회신을 이유로 목적을 삭제하거나 first-party ID가 있다는 이유만으로 새로운 목적을 자동 추가하지 않는다.

Apple의 추적 정의는 타사 데이터 결합을 통한 맞춤 광고뿐 아니라 광고 측정과 데이터 브로커 공유도
포함한다. 이번 답변의 전체 결론은 현재 구성에서 추적 No 신고가 가능하다는 제공자 확인이며,
개별 문장만 떼어 모든 광고 소스·SDK·향후 설정에 대한 일반적 비추적 보장으로 확대하지 않는다.
수집·연결 여부와 각 이용 목적은 최종 빌드에서 별도 검토한다.

매니페스트가 항상 최대 기능만을 신고한다는 설명은 **지원팀의 설명**으로 기록한다.
모든 앱·SDK의 수집 선언에 적용하는 Apple의 보편 규칙으로 단정하지 않는다. 이번에 확인한
공식 공개 문서는 지원 답변의 모든 세부 주장을 직접 명시하지 않으며, 실제 앱과 포함된
제3자 파트너의 처리를 정확하게 신고할 개발자의 책임은 유지된다.
SDK 파일·PrivacyInfo.xcprivacy·서명은 수정하지 않는다.

## App Review Notes 추가 문구

아래는 최종 출시 빌드에서도 위 구성이 유지되는 것을 확인한 뒤 사용할 문구다.
심사 Notes에는 아직 입력하지 않았다. 이후 2026-10-27 사용자 요청과 최종 약정 동의 확인을
거쳐 App Privacy 자체는 Publish를 완료했으며, 앱 버전의 심사 제출은 별도다.

```text
The app does not request App Tracking Transparency authorization and does not use IDFA for advertising.
Publisher first-party ID remains enabled. The app does not pass account identifiers to the ads SDK.
Google Mobile Ads SDK Support confirmed that this configuration does not perform cross-company tracking
and that Device ID may be declared as not used for tracking in App Store Connect.
The vendor-supplied SDK privacy manifest is retained unchanged, including its tracking declaration.
Device ID collection and applicable uses are disclosed separately in App Privacy.
```

## 근거와 후속 확인

- 사용자 제공 Sellside Support 회신: 이 문서의 기술 답변 요약 근거
- [Google iOS Privacy strategies](https://developers.google.com/admob/ios/privacy/strategies):
  ATT 승인과 IDFA, 광고 로드 시점, 자체 앱 데이터 기반 Publisher first-party ID 설명
- [Apple App Privacy Details](https://developer.apple.com/app-store/app-privacy-details/#tracking):
  실제 앱·제3자 파트너의 수집, 연결, 목적과 추적 정의 및 신고 갱신 책임
- 최종 출시용 Archive의 설정·통합 Privacy Report·콘솔 답변 대조와 심사 Notes 입력은 별도 단계
