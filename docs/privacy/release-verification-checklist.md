# 9번 최종 출시 빌드 점검

2026-10-27 기준 준비 절차다. 아래 항목은 수행 전이며 App Privacy 공개 완료와 구분한다.
8번은 자동 수집 true 빌드의 일반 배포 이력이 없고 첫 출시부터 false인 전제에서 해당 없음이다.
이전 자동 모드 내부 테스트 설치의 전환 제약은 별도로 보존한다.

## 1. 일반 출시 Archive 생성

App Store Connect에 이미 올린 번호를 피하고 새 빌드 번호를 선택한다. 아래 8은 예시이며
반드시 미사용 여부를 확인한다. 마케팅 버전은 1.0.0을 유지한다.

```bash
flutter build ipa --release \
  --build-name=1.0.0 \
  --build-number=8 \
  --dart-define=ENABLE_INTERNAL_CRASH_TEST=false \
  --dart-define=ENABLE_CRASHLYTICS_TEST=false
```

개발 flavor와 내부 전용 빌드 스크립트·export plist는 사용하지 않는다. 위 명령으로 새로 생성한
Archive를 사용하며, 내부 옵션이 켜진 기존 Archive를 재사용하지 않는다.
운영 Bundle ID, 운영 Firebase, `.env.prod`의 로그인 설정과 운영 Backend 적용을 확인한다.
이전 빌드의 Generated.xcconfig·심볼 또는 앱 설치만으로 새 빌드의 설정을 판단하지 않는다.

## 2. Archive 설정과 배포 가능 여부 확인

- 일반 Runner Release 구성과 iPhone 기기군, 버전·빌드 번호 확인
- 최종 앱 Info.plist의 `FirebaseCrashlyticsCollectionEnabled=false` 확인
- ATT 요청·purpose string이 없고 SDK·퍼스트 파티 ID 설정이 지원 문의 구성과 같은지 확인
- SDK Privacy Manifest를 그대로 보존하고 새 Archive의 통합 Privacy Report와 공개된 App Privacy 대조
- Xcode Organizer 배포는 일반 App Store 배포가 가능한 경로 사용. `TestFlight Internal Only` 선택 금지
- 업로드 처리 후 최종 앱 심사에 선택 가능한 빌드인지 확인하고 내부 그룹에서 먼저 설치

## 3. 최종 바이너리의 실제 기능 확인

새 설치는 데이터가 없는 별도 테스트 기기 사용을 우선한다. 기존 내부 테스트 설치를 사용한다면
설정·전송 큐가 남을 수 있으므로 새 설치 검증과 구분한다. 앱 삭제가 필요하면 로컬 데이터
손실을 고려해 테스트 기기·계정에서만 수행한다.

| 확인 | 통과 기준 |
| --- | --- |
| 메뉴 | 로그인 후 프로필 메뉴에 Crashlytics 테스트 항목 없음 |
| 게스트 | 추천·검색·음식 상세·레시피 표시 정상 |
| 로그인 | 운영 Apple·Google 로그인 및 회원 기능 정상 |
| 동의 | 서버 동의 복원·변경 정상, 다른 계정의 동의가 이어지지 않음 |
| 광고 | 광고를 클릭하지 않고 배너·전면 광고 표시와 미동의 시 NPA 적용 확인 |
| 오류·진단 | 새 설치에서 초기 자동 수집 비활성화 설정 확인, 미동의 실행에서 의도하지 않은 보고서 전송 여부 관찰 |
| 계정 삭제 | 삭제 가능한 전용 테스트 계정에서 앱 내 회원 탈퇴 완료·로그아웃 확인 |
| 법적 문서 | 앱과 스토어의 공개 URL 정상, 실제 시행 버전과 수집·전송 동작 일치 |

최종 빌드에는 충돌 메뉴가 없어 강제 충돌을 반복하지 않는다. 이미 내부 Release에서 확인한
동의 후 수신·철회 후 미수신은 해당 테스트 빌드의 결과로 유지하고, 최종 빌드는 테스트 옵션
제외·운영 설정·정상 기능을 확인한다. 보고서가 관찰되지 않았다는 사실만으로 모든 전송 경로를
증명한 것으로 기록하지 않는다.

## 4. 심사 제출 직전

- Distribution에서 내부 테스트 빌드 대신 검증한 최종 빌드 선택, 버전과 빌드 번호 재확인
- Google 광고 SDK의 정적 추적 선언과 실제 비추적 구성 설명을 App Review Notes에 추가
  ([확인된 문구](google-mobile-ads-sdk-support-response.md))
- 리뷰 계정·연락처·스크린샷·가격·배포 지역 등 기존 제출 항목 재확인
- 2026-11-21 시행 예정 문서는 현재 시행 문서로 간주하지 않음. 출시 시점의 실제 공개 문서·DB
  동의 버전·처리 동작이 일치해야 하며, 미적용 V8·대표 URL 전환은 배포 상태를 별도로 확인
- App Privacy는 공개 완료 상태를 확인하되 최종 SDK·동작이 달라지면 답변 재검토
- 검증 완료 후 앱 심사 제출은 별도 명시적 요청으로 진행
