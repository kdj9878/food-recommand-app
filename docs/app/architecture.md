# 앱 아키텍처

## 목적

Flutter 앱의 계층별 책임과 데이터 흐름을 설명한다. 모바일에서는 `AppVersionGate`로
버전 정책을 먼저 확인한 뒤 `AppBootstrap`을 생성하고 실제 앱은 `RecommendFoodApp`으로 구성한다.

## 주요 계층

| 경로 | 책임 | 대표 구성요소 |
| --- | --- | --- |
| `lib/app/` | 앱 초기화, 루트 의존성 생성, 전역 테마 | `AppBootstrap`, `RecommendFoodApp` |
| `lib/screens/` | 화면 상태와 사용자 상호작용 | 추천, 검색, 상세, 설정 화면 |
| `lib/controllers/` | 화면에서 분리할 비동기 상태와 도메인 흐름 | `FoodRecommendationController`, `FoodDetailController` |
| `lib/repositories/` | 앱과 API·인증 SDK 사이의 경계 | `ApiFoodRepository`, `ApiAuthRepository` |
| `lib/services/` | 저장소 정책과 독립 기능 | 행동 이벤트 큐, 온보딩 상태, 광고 |
| `lib/models/` | 화면과 Repository가 교환하는 불변 데이터 | `FoodItem`, `UserProfile`, 검색 필터 |
| `lib/widgets/` | 여러 화면에서 재사용하는 UI | 음식 카드, `HorizontalSwipePager` 캐러셀, 헤더, 튜토리얼 오버레이 |

## 의존성 방향

```text
AppBootstrap
  ├─ 환경 설정 및 인증 저장소 생성
  ├─ AuthenticatedRequestExecutor 생성
  ├─ ApiAuthRepository 생성
  ├─ ApiFoodRepository 생성
  └─ RecommendFoodApp에 Repository 전달

Screen
  ├─ Controller → Repository interface
  ├─ Repository interface → ApiRepository
  └─ Model ←→ Widget
```

화면과 Controller는 가능한 한 `FoodRepository`, `AuthRepository` 같은
인터페이스에 의존한다. 네트워크 구현은 앱 초기화 시 주입하고 테스트에서는
Mock 또는 Fake 구현으로 교체한다.

## 앱 시작 흐름

0. 모바일은 패키지 버전을 읽어 공통 HTTP 헤더를 설정하고 인증 없이 서버 버전 정책을 확인한다.
   필수 업데이트 또는 조회 실패면 앱 초기화를 보류하고 업데이트·재시도 화면을 유지한다.
1. 버전 정책을 통과한 뒤 오류 처리와 광고 SDK 초기화를 시작한다.
2. `.env` 및 빌드 환경에서 API 설정을 읽고 검증한다.
3. 첫 설치 여부를 확인하고 이전 설치의 인증 세션이 남아 있으면 제거한다.
4. 인증 저장소, 토큰 갱신기, 인증 요청 실행기를 생성한다.
5. 인증·음식 Repository와 미전송 행동 이벤트 큐를 연결한다.
6. 저장된 Refresh Token으로 로그인 세션을 복원한다.
7. 복원 성공 시 미전송 행동 이벤트를 재전송한다.
8. 온보딩 상태를 병렬 조회하고 `RecommendFoodApp`을 표시한다.

## 비동기 상태 관리 원칙

- Controller는 `ChangeNotifier`로 화면에 상태 변경을 알린다.
- 최신 요청만 반영해야 하는 조회는 증가하는 요청 ID를 사용한다.
- 화면이 dispose된 뒤에는 `notifyListeners`와 `setState`를 실행하지 않는다.
- 분석·행동 이벤트 실패는 사용자의 검색이나 상세 진입을 차단하지 않는다.
- 중복 탭과 재시도는 동일한 이벤트 ID를 재사용한다.

## 관련 문서

- [인증 흐름](authentication-flow.md)
- [Apple 로그인 구현 설계](apple-sign-in-design.md)
- [검색 흐름](search-flow.md)
- [추천 흐름](recommendation-flow.md)
- [행동 이벤트 전송](behavior-event-delivery.md)
- [앱 업데이트 안내](app-update-flow.md)
