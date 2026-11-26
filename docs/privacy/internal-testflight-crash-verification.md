# 운영 환경 내부 TestFlight 충돌 검증

운영 Bundle ID·Firebase·Backend를 유지한 내부 전용 Release 빌드의 수동 충돌 절차다.
일반 출시와 별도 산출물을 만들며 개발용 `crashlyticsTest` flavor를 사용하지 않는다.
과거 구현·실기기 확인 결과는 [Notion Crashlytics 검증 이력](https://app.notion.com/p/41902e5184fb81bbadf1f1652372c88d)에서 관리한다.

## 빌드 설정과 격리 범위

| 항목 | 내부 테스트 | 일반 출시 |
| --- | --- | --- |
| 빌드 모드·환경 | 일반 Release의 운영 설정 | 일반 Release의 운영 설정 |
| `ENABLE_INTERNAL_CRASH_TEST` | `true` | 미지정 또는 `false` |
| `ENABLE_CRASHLYTICS_TEST` | `false` | `false` |
| 충돌 메뉴 | 로그인 후 프로필 메뉴에서 표시 | 표시하지 않음 |
| export | `testFlightInternalTestingOnly=true` | 정상 App Store 배포용 export |

내부 옵션은 Firebase 프로젝트, `.env.prod`, Backend URL, SDK 수집 동의를 바꾸지 않는다.
두 테스트 옵션을 동시에 켜면 Firebase 초기화 전에 설정 오류로 차단한다.
내부 빌드에서는 로그인 사용자가 메뉴를 누르고 확인창의 `강제 종료`를 선택했을 때만 충돌한다.
앱 시작·로그인·Backend 응답으로 자동 충돌하지 않는다. 테스트 계정 권한이나 서버 API를 추가하지 않는다.

`test_scenario=manual_upload_migration` 고정 표식을 충돌 직전에 저장하며 사용자·기기 식별자는
추가하지 않는다. 표식 저장 실패 시 강제 충돌은 실행하지 않는다. 강제 충돌은 미동의 상태에서도
재현할 수 있지만 실제 보고서 전송·폐기는 기존 수동 모드의 동의·실행 적격성으로 결정한다.
표식은 보고서 제외 기능이 아니므로 운영 Crashlytics 지표·알림에 테스트 충돌이 반영될 수 있다.
전용 기기·계정으로 횟수를 최소화하고 빌드 번호와 표식으로 식별한다. 운영 광고 설정은 그대로이므로
이번 검증 중 광고를 의도적으로 클릭하지 않는다.

## 생성 및 업로드

1. App Store Connect에 아직 업로드하지 않은 빌드 번호를 선택한다. 현재 마케팅 버전이
   새 빌드를 접수할 수 있는 경우에만 `pubspec.yaml`의 버전을 유지한다. 이미 승인된 버전으로
   `Invalid Pre-Release Train` 또는 `CFBundleShortVersionString` 증가 요구가 발생하면
   Internal Only도 더 높은 마케팅 버전으로 새로 빌드해야 한다. 빌드 번호만 올리거나 기존
   Archive를 다시 업로드하는 것으로 해결되지 않는다. 이미 업로드한 빌드 번호는 재사용하지 않는다.
2. 아래 명령으로 Archive·IPA를 생성한다. 아래 `14`는 미사용인 경우에만 쓸 수 있는 예시다.

   ```bash
   bash scripts/build-internal-testflight.sh 14
   ```

   이 스크립트는 일반 Release와 독립된 테스트 옵션을 고정하고 내부 전용 export plist를 사용한다.
   개발용 flavor·API 재정의 인자를 받지 않는다. 개인 서명·인증 파일을 생성하거나 덮어쓰지 않는다.
   유효한 Apple Distribution 서명과 `.env.prod` 등의 기존 운영 설정은 준비되어 있어야 한다.
   빌드 과정의 기존 Crashlytics 심볼 업로드 단계는 실행될 수 있으나 IPA 업로드·테스터 배정은 자동화하지 않는다.
3. Xcode Organizer에서 새 Archive를 선택하고 Bundle ID가 운영 앱과 같은지, 버전·빌드 번호가
   맞는지 확인한다. `build/ios/ipa`의 IPA를 업로드하거나 Organizer에서 다시 배포할 경우
   반드시 **TestFlight Internal Only**를 선택한다. 일반 App Store 배포 export로 다시 내보내지 않는다.
4. App Store Connect 처리 완료 후 빌드가 **Internal**로 표시되는지 확인한다.
   본인만 있는 내부 테스트 그룹에만 배정한다. 기존 그룹의 자동 배포 설정도 확인한다.
5. 일반 출시 Archive는 테스트 옵션 없이 새로 빌드한다. 새 빌드 번호를 사용하고 충돌 메뉴가
   없는지 확인한다. 내부 테스트용 Archive를 재사용하지 않는다.

내부 제한은 Dart 옵션으로 강제되지 않고 Apple 배포 산출물의 export 설정으로 적용된다.
일반 `flutter build ipa`로 내부 옵션만 켜서 업로드하는 절차는 사용하지 않는다.

## 실기기 실행과 업데이트 확인

새 설치와 이전 자동 수집 모드의 SDK override가 남은 설치를 구분한다.
기존 설치 전환 검증의 적용 여부는 실제 배포 이력과 대상 설치 상태로 판단하고 근거를 기록한다.
해당 없음 판정은 전환 테스트 통과를 뜻하지 않으며, 정상 수신·철회 후 미수신 결과와도 구분한다.

1. 테스트할 운영 TestFlight 앱에서 오류·진단 동의 상태와 설치 빌드 번호를 기록한다.
2. 기존 데이터를 유지하려면 앱을 삭제하지 않고 새 내부 전용 빌드로 업데이트한다.
3. 첫 실행의 Charles 기록과 Firebase 수신 여부를 확인한다. 기존 자동 수집 override가 남은
   첫 전환 실행은 Dart 제어보다 먼저 전송될 가능성이 있으며 현재 보장 범위에 포함하지 않는다.
4. 수동 모드 정상 경로는 동의 저장 → 앱 종료·홈 화면 재실행 → 로그인 복원 → 프로필 메뉴 →
   `Crashlytics 테스트` → 확인창의 `강제 종료` → 홈 화면 재실행 순서로 확인한다.
   디버거는 연결하지 않는다. 운영 Firebase에서 해당 빌드·표식·충돌 시각으로 수신을 확인한다.
5. 미동의·철회 경로는 기존 동의 검증 절차를 적용한다. Charles 보고서 호스트 차단으로
   수신 여부를 가리는 것과 앱이 전송을 보류하는 동작을 혼동하지 않는다.

새 빌드의 충돌 버튼은 업데이트 전의 보고서를 만들어 주지 않는다. 기존 배포 빌드에 충돌 메뉴가
없고 미전송 보고서도 준비되지 않았다면, 첫 실행 설정 전환 확인만 기록한다. 이전 코드 기반
재현용 내부 빌드를 별도로 준비한 검증은 실제 기존 배포 바이너리의 검증과 구분한다.
이 작업은 자동 수집 재활성화나 SDK 큐 파일 조작을 추가하지 않는다.

## 검증 경계

- 빌드 옵션 검증, 충돌 표식 저장 순서·실패 처리, 기존 확인창 취소는 자동 테스트 대상이다.
- Apple 서명·내부 전용 표시, 실제 TestFlight 업데이트·운영 Firebase 수신은 실기기 확인 대상이다.
- Firebase 지원 사례 10434129 답변에서 GDT 인계 이후 공개 취소 API가 없음을 확인했다.
  기존 큐 취소는 확정된 SDK 제약이며, 첫 전환 실행에 저장된 자동 수집 true가 적용될 수 있다.
  false 저장 이후 후속 실행의 비활성화와 구분해 기록한다.
  [지원 답변 요약](https://app.notion.com/p/41902e5184fb816fac0fefa2048d4a01) 참고.

## 자동 검증과 결과 기록

```bash
flutter analyze
flutter test --coverage
python3 -m unittest scripts.tests.test_internal_testflight_build
```

자동 테스트는 빌드 인자·내부 전용 export·잘못된 옵션 차단과 제어기의 전송·삭제·실패·경합을 확인한다.
실제 Apple 서명·TestFlight 설치·Firebase 수신과 네이티브 전송 큐는 별도 실기기 검증 범위다.

새 검증 결과는 [Notion Crashlytics 검증 이력](https://app.notion.com/p/41902e5184fb81bbadf1f1652372c88d)에 다음 항목과 함께 기록한다.

- 실행 시점·앱 버전·빌드 번호, 개발/Profile/내부 Release/최종 출시 빌드 구분
- 새 설치·업데이트·기존 자동 수집 override 여부와 적용 제외 근거
- 시작 동의·철회·로그아웃·계정 전환 순서와 충돌·재실행 시각, 관찰 기간
- Charles의 동의 API 차단 여부·보고서 호스트 관찰과 Firebase 수신 여부
- 캡처·로그·수행 확인 중 근거 유형과 누락된 증적, 미검증·후속 범위

실제 식별자·토큰·보고서 원문은 기록하지 않는다. 개별 시각·관찰 기간·캡처가 없으면 그 한계를 명시한다.
미수신 관찰을 GDT 큐 취소의 증명으로 사용하지 않는다. 내부 테스트 결과를 최종 출시 빌드의 통과로 확대하지 않는다.

근거: [Apple 내부 테스터 안내](https://developer.apple.com/help/app-store-connect/test-a-beta-version/add-internal-testers),
[Apple TestFlight 배포 설명](https://developer.apple.com/tutorials/develop-in-swift/test-your-beta-app),
[Firebase 테스트 충돌 절차](https://firebase.google.com/docs/crashlytics/ios/test-implementation).
