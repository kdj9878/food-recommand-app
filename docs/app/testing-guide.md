# Flutter 앱 테스트 가이드

## 실행 명령

```bash
flutter analyze
flutter test
```

특정 파일만 실행할 때:

```bash
flutter test test/food_search_screen_test.dart
```

커버리지를 생성할 때:

```bash
flutter test --coverage
```

결과는 `coverage/lcov.info`에 생성된다.

## Charles로 Backend 장애 검증

VS Code의 `Flutter Crashlytics Test - Device (Charles)` 구성을 선택한다.
Backend URL에는 `http://<Mac의 LAN IP>:8080`, 프록시 입력에는
`<Mac의 LAN IP>:8888`을 지정한다. 프록시 포트는 Charles의 HTTP Proxy 설정을 따른다.
`.env`의 `API_BASE_URL`이 있으면 실행 구성의 주소보다 우선하므로 실행 구성의 주소를
사용할 때는 해당 값을 비워 둔다.

CLI에서는 `--dart-define=API_PROXY=<Mac의 LAN IP>:8888`로 전달할 수 있다.
미설정·빈 값은 직접 연결이며 Release에서는 지정해도 무시한다. 프록시 장애 시 직접
연결로 우회하지 않는다. `API_PROXY` 값의 변경·제거에는 재빌드가 필요하지만,
Charles의 차단 규칙은 실행 중에도 켜거나 끌 수 있다.

이 설정은 공통 `IoApiClient`를 사용하는 Backend 요청에만 적용된다. 광고·Crashlytics의
네이티브 SDK 요청에는 iPhone Wi-Fi의 Charles 프록시 설정을 사용한다. HTTP 로컬
Backend 검증에는 추가 인증서 처리가 필요하지 않다. HTTPS 인증서 검증을 우회하지
않으므로 HTTPS Backend의 SSL Proxying에는 Dart가 신뢰하는 인증서 구성이 별도로
필요할 수 있다. Charles 캡처에는 인증 헤더가 포함될 수 있으므로 원문을 공유하지 않는다.

## iOS 실기기와 Crashlytics 검증

`Flutter Crashlytics Test - Device`는 개발 Firebase 프로젝트에서 강제 충돌 수집을
확인하기 위한 Profile 구성이다. 일반 앱 기능 확인에는 Debug 구성을 사용한다.
빌드별 Firebase 환경은 [루트 README](../../README.md#ios-firebase와-crashlytics)를 따른다.

`crashlyticsTest` Scheme의 Run 설정은 Flutter 실기기 실행에 필요한 LLDB
(`Debug executable` 활성화)를 유지한다. 광고 로그 검증은 VS Code 실행 연결을 유지한
상태에서 진행한다. 강제 충돌 검증은 설치 후 실행 연결을 종료하고 iPhone 홈 화면에서
앱을 다시 열어 디버거가 없는 상태에서 진행한다. Scheme의 디버거 설정을 끄면 Flutter
실행 단계에서 오류가 발생할 수 있다.

처음 동의하거나 재동의했다면 앱을 한 번 재실행한 뒤 강제 충돌을 시험하고 다시 실행하여
수신을 확인한다. 이전 실행이 동의 상태를 유지했고 현재도 동의한 경우에만 전송한다.
게스트·철회·로그아웃을 거쳤거나 동의 조회에 실패한 실행, 동의 전후가 섞인 실행의
보고서는 전송 대상에서 제외한다. SDK가 이미 전송 처리한 보고서의 취소와 이전 자동
수집 설정이 남은 설치의 첫 전환 실행은 보장 범위가 아니다. 상세 검증은
[스토어 신고 점검표](../privacy/store-data-disclosure.md)를 따른다.

iOS 실기기에서 앱을 완전히 종료한 뒤 홈 화면에서 다시 여는 개발 검증에는 Profile
빌드를 사용한다. Debug 앱은 이 방식의 재실행이 제한된다. 개발 앱 ID·Firebase와 로컬
Backend를 유지하는 기준은 [이미지 배포·교체 확인](../food-image-publication.md#배포교체-확인)을 참고한다.

운영 Bundle ID를 유지한 내부 전용 Archive 생성은
`bash scripts/build-internal-testflight.sh <미사용 빌드 번호>`로 실행한다.
내부 옵션은 Firebase·Backend를 바꾸지 않으며 IPA 업로드는 자동 실행하지 않는다.
내부 배포 제한과 일반 출시 빌드 분리는
[내부 TestFlight 충돌 검증](../privacy/internal-testflight-crash-verification.md)을 따른다.

## 테스트 계층

| 계층 | 검증 대상 | 예시 |
| --- | --- | --- |
| 모델·유틸리티 | ID 생성, 멱등 전송 상태 | `event_id_generator_test`, `idempotent_event_delivery_tracker_test` |
| Controller | 로딩, 이동, 오래된 응답, 오류 상태 | 추천·상세 Controller 테스트 |
| Repository | URI, 인증 헤더, JSON 변환, 오류 매핑 | `api_food_repository_test`, `api_auth_repository_test` |
| 저장소·서비스 | 토큰 삭제 안전성, 큐 만료·재시도 | 세션 저장소, 행동 이벤트 큐 테스트 |
| Widget | 사용자 입력, 화면 상태, 이동 결과 | 검색·상세·루트 Widget 테스트 |
| 흐름 통합 | 여러 화면과 Repository 계약 연결 | `search_history_recommendation_flow_test` |

## 테스트 더블 기준

- HTTP 동작은 `ApiClient` Fake를 주입해 실제 네트워크를 사용하지 않는다.
- 인증 저장은 `MemoryAuthSessionStore` 또는 목적별 기록 Fake를 사용한다.
- 음식·인증 화면은 Repository 인터페이스의 Mock 또는 Fake를 사용한다.
- 시간에 의존하는 큐 정책은 `now` 함수를 주입해 고정 시각으로 검증한다.
- 이벤트 ID는 생성 함수를 주입해 재시도 시 동일 ID 사용 여부를 검증한다.

## 필수 분기

새 비동기 기능에는 최소한 다음 테스트를 고려한다.

- 성공
- 사용자에게 표시할 실패
- 부가 기능 실패가 핵심 흐름을 막지 않는 경우
- 중복 호출 또는 빠른 연속 입력
- 새 요청보다 늦게 도착한 이전 응답
- 화면 또는 Controller dispose 이후 완료
- 인증 401, 갱신 성공, 갱신 후 재실패
- 로컬 저장 값 손상 또는 저장소 예외

## 행동 이벤트 테스트

검색·추천 선택 이벤트 변경 시 다음을 유지한다.

1. 요청 본문에 컨텍스트 ID, 이벤트 ID, 음식 ID, 위치가 포함된다.
2. 동시 중복 선택은 한 번만 전송된다.
3. 실패 재시도는 같은 이벤트 ID를 사용한다.
4. 실패 이벤트는 임시 큐에 남는다.
5. 앱 복구 전송 성공 후 큐에서 제거된다.
6. 만료와 최대 실패 횟수에 도달한 이벤트는 폐기된다.
7. 로그아웃과 회원 탈퇴 시 큐가 삭제된다.

## 검색·추천 화면 테스트

- 검색어 입력과 필터 선택만으로 결과가 표시되지 않는지 확인한다.
- 검색 확정 시 키보드가 닫히고 결과가 표시되는지 확인한다.
- 로그인 회원의 확정 검색에만 검색 세션이 생성되는지 확인한다.
- 추천 목록이 최대 10개로 제한되는지 확인한다.
- 추천 캐러셀이 드래그에 맞춰 이동·확대되고 양방향 스와이프와 옆 사진 선택으로 전환되는지 확인한다.
- 여러 화면 폭에서 중앙 카드와 양옆 사진이 보이되 정지 상태의 양옆 음식명·설명은 화면 밖에 있는지 확인한다.
- 짧은 드래그·터치 취소 시 원위치로 복귀하고 튜토리얼이 진행되지 않는지 확인한다.
- 중앙 카드 선택만 상세 화면과 선택 이벤트로 연결되고, 목록 양끝 이동은 새 추천을 불러오는지 확인한다.
- 오래된 성공·실패 응답이 최신 화면 상태를 덮어쓰지 않는지 확인한다.
- 선택 이벤트 실패가 상세 화면 이동을 막지 않는지 확인한다.

## 테스트 이름과 구조

- 테스트 이름은 사용자 행동 또는 보장하는 정책을 한국어 문장으로 작성한다.
- Arrange, Act, Assert가 구분되도록 준비 코드와 검증 사이에 빈 줄을 둔다.
- 하나의 테스트는 하나의 정책 실패 원인을 설명하도록 구성한다.
- 구현 세부 호출 횟수보다 외부에서 관찰되는 상태와 요청 계약을 우선 검증한다.

## 변경 완료 기준

1. 변경된 정책의 단위 또는 Widget 테스트가 추가·갱신됐다.
2. `flutter analyze`가 통과한다.
3. 전체 `flutter test`가 통과한다.
4. 관련 앱 문서와 API 문서 링크가 유효하다.
5. 실패 로그에 토큰이나 개인정보가 노출되지 않는다.
