# 화면 이동

## 주요 화면 관계

```text
AppBootstrap
  └─ RecommendFoodApp
      └─ FoodRecommendationScreen
          ├─ FoodSearchScreen
          │   └─ FoodDetailScreen
          ├─ FoodDetailScreen
          ├─ 로그인 / 자동 회원가입 / 선택 동의
          ├─ LikedFoodsScreen (회원)
          │   ├─ FoodDetailScreen
          │   └─ LikedFoodsRouletteScreen
          │       └─ FoodDetailScreen
          └─ ProfileMenuScreen
              ├─ ReleaseNotesScreen (전체 사용자)
              ├─ 로그아웃 (회원)
              └─ SettingsScreen (회원)
                  ├─ PrivacyConsentSettingsScreen
                  └─ RecommendationListSettingsScreen
```

## 화면별 입력과 반환

| 화면 | 주요 입력 | 반환 값 |
| --- | --- | --- |
| `FoodRecommendationScreen` | Repository, 사용자 프로필, 튜토리얼 플래그 | 루트 화면으로 별도 반환 없음 |
| `FoodSearchScreen` | Repository, 사용자 프로필 | 상세 화면에서 변경된 `UserProfile?` |
| `FoodDetailScreen` | 음식, Repository, 사용자 프로필 | 로그인·회원가입 후 갱신된 `UserProfile?` |
| `ProfileMenuScreen` | 사용자 프로필, 메뉴 콜백 | 콜백으로 상위 화면이 이동 처리 |
| `ReleaseNotesScreen` | 공개 내역 Repository | 반환 없음, 뒤로 가면 메뉴 복귀 |
| `LikedFoodsScreen` | Repository, 사용자 프로필 | 룰렛·상세에서 갱신된 프로필 전달 |
| `LikedFoodsRouletteScreen` | 좋아요 음식 2개 이상 | 상세 화면에서 갱신된 `UserProfile?` |
| `SettingsScreen` | Repository, 사용자 프로필 | `SettingsResult` |
| `ProfileEditScreen` | 현재 프로필 | 변경된 `UserProfile` |
| `RecommendationListSettingsScreen` | Repository | 저장 성공 여부 `bool` |

## 추천 화면에서의 이동

- 중앙 추천 카드를 선택하면 선택 이벤트를 기록하고 음식 상세 화면을 연다.
- 좌우 드래그나 양옆 미리보기 사진 선택은 캐러셀의 현재 음식만 변경한다. 음식 전환 완료 후 중앙 카드를 다시 선택해야 상세 화면이 열린다.
- 검색 버튼은 음식 검색 화면을 연다.
- 게스트의 로그인 버튼은 로그인·회원가입 흐름을 실행한다.
- 메뉴 아이콘은 로그인 여부와 무관하게 공통 메뉴 화면을 슬라이드 전환으로 연다.
- 게스트는 상단 로그인 버튼과 메뉴 아이콘을 함께 표시하며, 메뉴에는 업데이트 내역만 표시된다.
- 회원 메뉴에는 설정·업데이트 내역·로그아웃이 표시된다. 좋아요 목록은 상단 하트 버튼으로 연다.
- 로그인은 상단 로그인 버튼에서 실행한다. 취소하면 게스트 상태가 유지되며,
  성공 후 메뉴를 다시 열면 회원 메뉴가 표시된다.
- 업데이트 내역은 인증 없이 조회하고, 뒤로 가면 직전 메뉴로 복귀한다.

상세·검색·좋아요 화면에서 로그인이 완료되면 변경된 프로필을 상위 화면으로 반환해
루트 사용자 상태를 즉시 갱신한다.

## 설정 결과

`SettingsScreen`은 문자열이나 여러 nullable 값 대신 sealed 결과 타입을 사용한다.

| 결과 | 의미 | 추천 화면 처리 |
| --- | --- | --- |
| `SettingsProfileUpdated` | 프로필 변경 완료 | 루트 사용자 프로필 교체 |
| `SettingsAccountDeleted` | 회원 탈퇴 완료 | 게스트 상태로 전환 |

추천 조건만 저장한 경우에는 사용자 프로필 자체가 바뀌지 않으며 추천 목록을 다시
조회할 수 있도록 완료 콜백을 사용한다.

## 이동 방식

- 일반적인 상세 진입에는 `MaterialPageRoute`를 사용한다.
- 메뉴 성격의 화면에는 공통 `createSlidePageRoute` 전환을 사용한다.
- 로그인 안내는 바텀시트를 사용하고 공통 메뉴는 독립 화면을 사용한다.
- 비동기 화면 반환 후에는 `mounted`를 확인한 뒤 현재 화면 상태를 갱신한다.

## 변경 시 확인사항

1. 로그인 상태가 바뀌면 루트 화면까지 최신 프로필이 전달되는가?
2. 화면 반환 타입이 nullable인 이유가 명확한가?
3. 선택 이벤트 전송을 기다리느라 화면 이동이 지연되지 않는가?
4. 튜토리얼 완료 콜백이 화면 이동 중 중복 호출되지 않는가?
5. 회원 탈퇴 후 회원 전용 화면이 스택에 남지 않는가?
