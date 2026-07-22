import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_constants.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/auth_session.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/member_recommendation_preferences.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/models/recommendation_option.dart';
import 'package:recommend_food_app/models/recommendation_preferences.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/models/update_user_profile.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/liked_foods_screen.dart';
import 'package:recommend_food_app/screens/recommendation_list_settings_screen.dart';
import 'package:recommend_food_app/screens/settings_screen.dart';
import 'package:recommend_food_app/screens/sign_up_screen.dart';
import 'package:recommend_food_app/widgets/auth_action_button.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

Finder findAppLogo() => find.image(const AssetImage(AppAssets.logo));

void main() {
  testWidgets('shows recommended food and opens detail tabs', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(findAppLogo(), findsOneWidget);
    expect(find.text('추천 음식'), findsNothing);
    expect(find.text('메추리'), findsNothing);
    expect(find.text('김치찌개'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('사용자 레시피'), findsNothing);
    expect(find.text('AI 간단 레시피'), findsOneWidget);

    await tester.tap(find.text('AI 간단 레시피'));
    await tester.pumpAndSettle();

    expect(find.text('김치찌개 AI 간단 레시피'), findsOneWidget);
    expect(find.text('필요한 재료'), findsOneWidget);
    expect(find.text('김치'), findsOneWidget);
    expect(find.text('300g'), findsOneWidget);

    await tester.drag(find.byType(ListView).last, const Offset(0, -360));
    await tester.pumpAndSettle();

    expect(find.text('간단한 레시피'), findsOneWidget);
    expect(find.text('김치와 돼지고기를 먹기 좋은 크기로 자릅니다.'), findsOneWidget);
  });

  testWidgets('opens dedicated food search screen and selects result', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(findAppLogo(), findsOneWidget);
    expect(find.text('추천 음식'), findsNothing);
    expect(find.text('메추리'), findsNothing);
    expect(find.byType(TextField), findsNothing);

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('음식 이름을 입력하세요.'), findsOneWidget);
    expect(find.text('최근 검색어'), findsNothing);
    expect(find.text('인기 검색어'), findsNothing);
    expect(find.text('요리 유형'), findsOneWidget);
    expect(find.text('카테고리'), findsOneWidget);
    expect(find.text('태그'), findsOneWidget);
    expect(find.text('요리 유형 선택'), findsOneWidget);
    expect(find.text('카테고리 선택'), findsOneWidget);
    expect(find.text('태그 선택'), findsOneWidget);
    expect(find.text('마라탕'), findsNothing);
    expect(find.text('검색 결과가 없습니다.'), findsNothing);

    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);
    expect(find.text('설명'), findsOneWidget);

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(findAppLogo(), findsOneWidget);
    expect(find.text('추천 음식'), findsNothing);
    expect(find.text('메추리'), findsNothing);
    expect(find.byType(TextField), findsNothing);
    expect(find.text('로그인'), findsOneWidget);
  });

  testWidgets('dedicated search uses whole food search results', (
    tester,
  ) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _WholeFoodSearchRepository()),
    );

    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('마라탕'), findsNothing);

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);
    expect(find.text('설명'), findsOneWidget);
  });

  testWidgets('search filters show selections and close on outside tap', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('요리 유형 선택'));
    await tester.pumpAndSettle();

    expect(find.text('한국'), findsOneWidget);
    expect(find.text('중국'), findsOneWidget);

    await tester.tap(find.byType(TextField));
    await tester.pumpAndSettle();

    expect(find.text('한국'), findsNothing);
    expect(find.text('중국'), findsNothing);

    await tester.tap(find.text('카테고리 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('국물'));
    await tester.pumpAndSettle();

    expect(find.text('국물'), findsWidgets);
    expect(find.text('검색 결과가 없습니다.'), findsNothing);

    await tester.tap(find.text('태그 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('매운맛'));
    await tester.pumpAndSettle();

    expect(find.text('매운맛'), findsWidgets);
  });

  testWidgets('search failure keeps filters visible', (tester) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _SearchFailureFoodRepository()),
    );

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.pumpAndSettle();

    expect(find.text('요리 유형'), findsOneWidget);
    expect(find.text('카테고리'), findsOneWidget);
    expect(find.text('태그'), findsOneWidget);
    expect(find.text('검색 실패'), findsOneWidget);
  });

  testWidgets('stale search failure does not replace latest results', (
    tester,
  ) async {
    final foodRepository = _DeferredSearchFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), '이전 검색');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.enterText(find.byType(TextField), '최신 검색');
    await tester.pump(const Duration(milliseconds: 240));

    foodRepository.completeSearch('최신 검색', [mockFoods.first]);
    await tester.pump();
    expect(find.text(mockFoods.first.name), findsOneWidget);

    foodRepository.failSearch('이전 검색', '이전 검색 실패');
    await tester.pump();
    expect(find.text(mockFoods.first.name), findsOneWidget);
    expect(find.text('이전 검색 실패'), findsNothing);
  });

  testWidgets('opens food detail by loading selected food detail', (
    tester,
  ) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(foodRepository.detailCallCount, 1);
    expect(find.text('테스트 상세 설명 1'), findsOneWidget);
  });

  testWidgets('keeps recommendation position after returning from detail', (
    tester,
  ) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: foodRepository,
        authRepository: _CapturingAuthRepository(),
        userProfile: const UserProfile.signedIn(name: '회원 이름'),
      ),
    );
    await tester.pumpAndSettle();

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pumpAndSettle();
    expect(find.text('테스트 음식 2'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    final callsAfterOpeningDetail = foodRepository.callCount;

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(foodRepository.callCount, callsAfterOpeningDetail);
    expect(find.text('테스트 음식 2'), findsOneWidget);
  });

  testWidgets('shows google login modal when guest taps food like button', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsOneWidget);
    expect(find.text('Google로 로그인'), findsOneWidget);
  });

  testWidgets('sign up from detail updates recommendation screen profile', (
    tester,
  ) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _RecommendationOptionsFoodRepository()),
    );

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 로그인'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsOneWidget);

    await tester.tap(find.text('가입하기'));
    await tester.pumpAndSettle();

    expect(find.text('로그인'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
    expect(find.text('프로필 아이콘을 눌러주세요'), findsOneWidget);
  });

  testWidgets('shows backend sort options on video tab', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();

    expect(find.text('최신순'), findsOneWidget);
    expect(find.text('추천순'), findsOneWidget);
    expect(find.text('조회수순'), findsOneWidget);

    await tester.tap(find.text('추천순'));
    await tester.pumpAndSettle();

    expect(find.text('두부 한 모 김치찌개와 계란말이 먹방'), findsOneWidget);
  });

  testWidgets('stale video response does not replace latest sort results', (
    tester,
  ) async {
    final foodRepository = _DeferredMukbangFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    await tester.tap(find.text('추천순'));
    await tester.pump();

    foodRepository.complete(SortOption.likes, [_testMukbangVideo('최신 정렬 결과')]);
    await tester.pump();
    expect(find.text('최신 정렬 결과'), findsOneWidget);

    foodRepository.complete(SortOption.latest, [_testMukbangVideo('이전 정렬 결과')]);
    await tester.pump();
    expect(find.text('최신 정렬 결과'), findsOneWidget);
    expect(find.text('이전 정렬 결과'), findsNothing);
  });

  testWidgets('loads more mukbang videos when scrolled to the bottom', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();

    await tester.scrollUntilVisible(
      find.text('두부 한 모 김치찌개와 계란말이 먹방'),
      100,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('두부 한 모 김치찌개와 계란말이 먹방'), findsOneWidget);
  });

  testWidgets('shows login button when user is signed out', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.text('로그인'), findsOneWidget);
    expect(find.byIcon(Icons.person_rounded), findsNothing);
  });

  testWidgets('login button shows google login modal without signing in', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsOneWidget);
    expect(find.text('Google로 로그인'), findsOneWidget);
    expect(find.byIcon(Icons.person_rounded), findsNothing);
  });

  testWidgets('opens sign up screen when google account is not registered', (
    tester,
  ) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _RecommendationOptionsFoodRepository()),
    );

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 로그인'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsOneWidget);
    expect(find.text('이름'), findsOneWidget);
    expect(find.text('성별'), findsOneWidget);
    expect(find.text('출생 연도'), findsOneWidget);

    await tester.tap(find.text('가입하기'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsNothing);
    expect(find.text('프로필 아이콘을 눌러주세요'), findsOneWidget);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
    final profileSpotlight = tester.getRect(
      find.byKey(const ValueKey('featureCoachSpotlight')),
    );
    final skipButton = tester.getRect(find.widgetWithText(TextButton, '건너뛰기'));
    expect(skipButton.top, greaterThan(profileSpotlight.bottom));

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('설정 버튼을 눌러주세요'), findsOneWidget);
    expect(find.text('프로필 아이콘을 눌러주세요'), findsNothing);
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();

    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsOneWidget);
    expect(
      tester.getCenter(find.byKey(const ValueKey('featureCoachSpotlight'))),
      tester.getCenter(
        find.byKey(const ValueKey('recommendationListSettingsButton')),
      ),
    );
    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();

    expect(find.text('추천받을 음식의 요리 유형'), findsOneWidget);
    expect(find.text('내 취향에 맞는 추천 음식 리스트를 만들어보세요'), findsOneWidget);

    await tester.tap(find.text('중식'));
    await tester.pumpAndSettle();

    expect(find.text('내 취향에 맞는 추천 음식 리스트를 만들어보세요'), findsNothing);

    await tester.pageBack();
    await tester.pumpAndSettle();

    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsNothing);

    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();

    await tester.tap(find.widgetWithText(FilledButton, '저장'));
    await tester.pumpAndSettle();

    expect(find.text('추천 음식 리스트 설정'), findsNothing);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
    expect(find.text('프로필 아이콘을 눌러주세요'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('프로필'), findsOneWidget);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
  });

  testWidgets('shows recommendation screen when google account is registered', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(
        authRepository: MockAuthRepository(isRegistered: true),
      ),
    );

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 로그인'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsNothing);
    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('내 취향에 맞는 추천 음식 리스트를 만들어보세요'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
  });

  testWidgets('completes recommendation settings tutorial when skipped', (
    tester,
  ) async {
    var tutorialCompleted = false;
    await tester.pumpWidget(
      MaterialApp(
        home: RecommendationListSettingsScreen(
          foodRepository: _RecommendationOptionsFoodRepository(),
          authRepository: const MockAuthRepository(isRegistered: true),
          showTutorial: true,
          onTutorialCompleted: () {
            tutorialCompleted = true;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(tutorialCompleted, isTrue);
    expect(find.text('내 취향에 맞는 추천 음식 리스트를 만들어보세요'), findsNothing);
  });

  testWidgets('notifies settings tutorial completion once after saving', (
    tester,
  ) async {
    var completionCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: _RecommendationOptionsFoodRepository(),
          authRepository: const MockAuthRepository(isRegistered: true),
          userProfile: const UserProfile.signedIn(),
          showRecommendationSettingsTutorial: true,
          onRecommendationSettingsSaved: () async {
            completionCount += 1;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('중식'));
    await tester.pumpAndSettle();

    expect(completionCount, 0);

    await tester.tap(find.widgetWithText(FilledButton, '저장'));
    await tester.pumpAndSettle();

    expect(completionCount, 1);
  });

  testWidgets('completes settings tutorial after selecting and going back', (
    tester,
  ) async {
    var completionCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: _RecommendationOptionsFoodRepository(),
          authRepository: const MockAuthRepository(isRegistered: true),
          userProfile: const UserProfile.signedIn(),
          showRecommendationSettingsTutorial: true,
          onRecommendationSettingsSaved: () async {
            completionCount += 1;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('중식'));
    await tester.pumpAndSettle();

    expect(completionCount, 0);

    await tester.pageBack();
    await tester.pumpAndSettle();

    expect(completionCount, 1);
    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsNothing);
  });

  testWidgets('keeps settings tutorial when going back without selecting', (
    tester,
  ) async {
    var completionCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: _RecommendationOptionsFoodRepository(),
          authRepository: const MockAuthRepository(isRegistered: true),
          userProfile: const UserProfile.signedIn(),
          showRecommendationSettingsTutorial: true,
          onRecommendationSettingsSaved: () async {
            completionCount += 1;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(completionCount, 0);
    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsOneWidget);
  });

  testWidgets('sign up sends gender code and limits name to 10 characters', (
    tester,
  ) async {
    final authRepository = _CapturingAuthRepository();

    await tester.pumpWidget(
      MaterialApp(
        home: SignUpScreen(
          account: const SsoAccount(
            provider: AuthProvider.google,
            externalId: 'google-user',
            email: 'user@example.com',
            idToken: 'id-token',
          ),
          authRepository: authRepository,
        ),
      ),
    );

    await tester.enterText(find.byType(TextFormField), '가나다라마바사아자차카');
    await tester.tap(find.text('여'));
    await tester.tap(find.text('가입하기'));
    await tester.pumpAndSettle();

    expect(authRepository.lastProfile?.name, '가나다라마바사아자차');
    expect(authRepository.lastProfile?.gender, 'F');
  });

  testWidgets('shows default profile icon when signed in', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AuthActionButton(
            userProfile: const UserProfile.signedIn(),
            onLoginPressed: () {},
            onProfilePressed: () {},
          ),
        ),
      ),
    );

    expect(find.text('로그인'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
  });

  testWidgets('shows profile menu when profile icon is tapped', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('회원 이름'), findsOneWidget);
    expect(find.text('좋아요 한 음식'), findsOneWidget);
    expect(find.text('설정'), findsOneWidget);
    expect(find.text('Crashlytics 테스트'), findsOneWidget);
    expect(find.text('로그아웃'), findsOneWidget);
  });

  testWidgets('shows a confirmation before the Crashlytics test crash', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Crashlytics 테스트'));
    await tester.pumpAndSettle();

    expect(find.byType(AlertDialog), findsOneWidget);
    expect(find.text('강제 종료'), findsOneWidget);

    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsNothing);
  });

  testWidgets('opens settings screen from profile menu', (tester) async {
    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: _RecommendationOptionsFoodRepository(),
        userProfile: const UserProfile.signedIn(name: '회원 이름'),
      ),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();

    expect(find.text('프로필 변경'), findsOneWidget);
    expect(find.text('추천 음식 리스트 설정'), findsOneWidget);
    expect(find.text('사용 방법 다시 보기'), findsNothing);
    expect(find.text('회원 탈퇴'), findsOneWidget);
    await tester.tap(find.text('추천 음식 리스트 설정'));
    await tester.pumpAndSettle();

    expect(find.text('추천받을 음식의 요리 유형'), findsOneWidget);
    expect(find.text('한식'), findsOneWidget);
    expect(find.text('동남아식'), findsOneWidget);
    expect(find.text('추천받을 음식의 카테고리'), findsOneWidget);
    expect(find.text('국물'), findsOneWidget);
    expect(find.text('밥/덮밥'), findsOneWidget);

    await tester.tap(find.text('동남아식'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, '저장'));
    await tester.pumpAndSettle();

    expect(find.text('프로필 변경'), findsOneWidget);
    expect(find.text('추천받을 음식의 요리 유형'), findsNothing);
  });

  testWidgets('deletes account from settings and returns to signed out state', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('회원 탈퇴'));
    await tester.pumpAndSettle();

    expect(find.byType(AlertDialog), findsOneWidget);
    expect(find.text('탈퇴하면 계정과 관련 데이터가 삭제됩니다. 계속하시겠습니까?'), findsOneWidget);

    await tester.tap(find.widgetWithText(FilledButton, '탈퇴'));
    await tester.pumpAndSettle();

    expect(findAppLogo(), findsOneWidget);
    expect(find.text('로그인'), findsOneWidget);
    expect(find.byIcon(Icons.person_rounded), findsNothing);
  });

  testWidgets('opens liked foods screen and removes liked foods', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('좋아요 한 음식'));
    await tester.pumpAndSettle();

    expect(find.text('전체 삭제'), findsOneWidget);
    expect(find.byKey(const ValueKey('likedFoodList')), findsOneWidget);
    expect(find.text('김치찌개'), findsOneWidget);

    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('연어덮밥'), findsOneWidget);

    await tester.drag(
      find.byKey(const ValueKey('likedFood-김치찌개')),
      const Offset(-500, 0),
    );
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsNothing);
    expect(find.text('마라탕'), findsOneWidget);

    await tester.drag(
      find.byKey(const ValueKey('likedFoodList')),
      const Offset(0, -500),
    );
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('돈카츠'), findsOneWidget);

    await tester.tap(find.text('전체 삭제'));
    await tester.pumpAndSettle();

    expect(find.text('정말로 삭제하시겠습니까?'), findsOneWidget);

    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식이 없습니다.'), findsNothing);

    await tester.tap(find.text('전체 삭제'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, '전체 삭제'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식이 없습니다.'), findsOneWidget);
  });

  testWidgets('opens roulette screen when at least two liked foods exist', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(
        userProfile: UserProfile.signedIn(name: '회원 이름'),
        showRouletteTutorial: true,
      ),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('좋아요 한 음식'));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('likedFoodsRouletteButton')),
      findsOneWidget,
    );
    expect(find.text('5개의 음식 중 하나를 골라드려요'), findsOneWidget);
    expect(find.text('좋아요 음식으로 룰렛을 돌려보세요'), findsOneWidget);
    await tester.pump();
    expect(
      tester.getCenter(find.byKey(const ValueKey('featureCoachSpotlight'))),
      tester.getCenter(find.byKey(const ValueKey('likedFoodsRouletteButton'))),
    );

    await tester.tap(find.byKey(const ValueKey('likedFoodsRouletteButton')));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 음식 룰렛'), findsOneWidget);
    expect(find.byTooltip('뒤로가기'), findsOneWidget);
    expect(find.text('룰렛 돌리기 버튼을 눌러보세요'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('likedFoodsRouletteWheel')),
      findsOneWidget,
    );

    final spinButton = find.byKey(
      const ValueKey('spinLikedFoodsRouletteButton'),
    );
    await tester.ensureVisible(spinButton);
    await tester.pumpAndSettle();
    expect(
      tester.getCenter(find.byKey(const ValueKey('featureCoachSpotlight'))),
      tester.getCenter(spinButton),
    );
    final messageBottom = tester
        .getBottomLeft(find.byKey(const ValueKey('featureCoachMessage')))
        .dy;
    final spotlightTop = tester
        .getTopLeft(find.byKey(const ValueKey('featureCoachSpotlight')))
        .dy;
    expect(messageBottom, lessThan(spotlightTop));
    await tester.tap(spinButton);
    await tester.pump();
    expect(find.text('룰렛 돌리기 버튼을 눌러보세요'), findsNothing);
    await tester.pump(const Duration(milliseconds: 3300));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('selectedFoodResult')), findsOneWidget);
    expect(find.text('오늘의 음식'), findsNothing);
    expect(find.text('상세 보기'), findsNothing);
    expect(find.text('다시 돌리기'), findsOneWidget);

    final detailButton = find.byKey(const ValueKey('selectedFoodDetailButton'));
    await tester.ensureVisible(detailButton);
    await tester.tap(detailButton);
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('AI 간단 레시피'), findsOneWidget);

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식'), findsOneWidget);
    expect(find.text('좋아요 음식으로 룰렛을 돌려보세요'), findsNothing);
    expect(find.byKey(const ValueKey('featureCoachSpotlight')), findsNothing);
  });

  testWidgets(
    'shows like guide when roulette is selected without liked foods',
    (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: LikedFoodsScreen(
            foodRepository: _WholeFoodSearchRepository(),
            authRepository: const MockAuthRepository(isRegistered: true),
            userProfile: const UserProfile.signedIn(name: '회원 이름'),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('좋아요 한 음식이 2개 이상 필요해요'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('likedFoodsRouletteButton')));
      await tester.pumpAndSettle();

      expect(find.byType(AlertDialog), findsOneWidget);
      expect(find.text('좋아요 한 음식을 추가해 주세요'), findsOneWidget);
      expect(find.text('룰렛을 돌리려면 음식 상세 화면에서 좋아요를 먼저 추가해 주세요.'), findsOneWidget);
    },
  );

  testWidgets('opens profile edit screen from settings', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '테스트회원')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('프로필 변경'));
    await tester.pumpAndSettle();

    expect(find.text('프로필 이미지'), findsNothing);
    expect(find.text('이미지 변경'), findsNothing);
    expect(find.text('기본 이미지로 변경'), findsNothing);
    expect(find.widgetWithText(TextFormField, '테스트회원'), findsOneWidget);
    expect(find.text('회원 성별'), findsOneWidget);
    expect(find.text('남'), findsOneWidget);
    expect(find.text('여'), findsOneWidget);
    expect(find.text('출생 연도'), findsOneWidget);
    expect(find.text('출생 연도를 선택해 주세요'), findsOneWidget);
    expect(find.text('선택 입력'), findsNWidgets(2));
  });

  testWidgets('saves profile changes and refreshes signed in user name', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('프로필 변경'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField), '새회원이름');
    await tester.tap(find.text('저장'));
    await tester.pumpAndSettle();

    expect(findAppLogo(), findsOneWidget);

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('새회원이름'), findsOneWidget);
    expect(find.text('회원 이름'), findsNothing);
  });

  testWidgets('shows birth year options directly under the profile field', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('프로필 변경'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('출생 연도를 선택해 주세요'));
    await tester.pumpAndSettle();

    expect(find.text('미선택'), findsOneWidget);
    expect(find.text('${DateTime.now().year}년'), findsOneWidget);
  });

  testWidgets('left swipe moves next and right swipe moves previous', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsOneWidget);
  });

  testWidgets('recommendations are limited to 10 and reset at both edges', (
    tester,
  ) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));

    expect(foodRepository.callCount, 1);
    expect(find.text('테스트 음식 1'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(320, 0), 1200);
    await tester.pump();

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 2);
    expect(find.text('테스트 음식 1'), findsOneWidget);

    for (var index = 0; index < 9; index++) {
      await tester.fling(
        find.byType(FoodHeroCard),
        const Offset(-320, 0),
        1200,
      );
      await tester.pumpAndSettle();
    }

    expect(find.text('테스트 음식 10'), findsOneWidget);
    expect(find.text('테스트 음식 11'), findsNothing);

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pump();

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 3);
    expect(find.text('테스트 음식 1'), findsOneWidget);
  });

  testWidgets('signed in recommendations use member recommendation settings', (
    tester,
  ) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: foodRepository,
        authRepository: _CapturingAuthRepository(),
        userProfile: const UserProfile.signedIn(name: '회원 이름'),
      ),
    );
    await tester.pumpAndSettle();

    expect(foodRepository.lastFilter?.cuisineTypes, ['KR']);
    expect(foodRepository.lastFilter?.categories, ['SOUP']);
  });
}

class _CountingFoodRepository implements FoodRepository {
  int callCount = 0;
  int detailCallCount = 0;
  RecommendationFilter? lastFilter;

  @override
  List<FoodItem> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) {
    callCount += 1;
    lastFilter = filter;
    return List.generate(12, (index) {
      final number = index + 1;
      return FoodItem(
        id: '$number',
        name: '테스트 음식 $number',
        cuisineType: '테스트 요리 유형 $number',
        shortDescription: '테스트 설명 $number',
        description: '테스트 상세 설명 $number',
        imageUrl: 'https://example.com/food-$number.jpg',
        tags: const ['테스트'],
        videos: const [],
      );
    });
  }

  @override
  FoodItem getFoodDetail(FoodItem food) {
    detailCallCount += 1;
    return getRecommendedFoods().firstWhere((item) => item.id == food.id);
  }

  @override
  List<FoodItem> searchFoods(FoodSearchFilter filter) {
    final query = filter.query;
    return getRecommendedFoods()
        .where((food) => food.name.contains(query))
        .toList();
  }

  @override
  FoodSearchOptions getFoodSearchOptions() {
    return const FoodSearchOptions(cuisineTypes: [], categories: [], tags: []);
  }

  @override
  List<FoodItem> getLikedFoods() => getRecommendedFoods().take(5).toList();

  @override
  RecommendationPreferences getRecommendationPreferences() {
    return const RecommendationPreferences(
      cuisineTypes: [RecommendationOption(code: 'KR', name: '한식')],
      categories: [RecommendationOption(code: 'SOUP', name: '국물')],
    );
  }

  @override
  void addLikedFood(FoodItem food) {}

  @override
  void removeLikedFood(FoodItem food) {}

  @override
  List<MukbangVideo> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) => food.videos;
}

class _RecommendationOptionsFoodRepository implements FoodRepository {
  @override
  List<FoodItem> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) {
    return mockFoods;
  }

  @override
  FoodItem getFoodDetail(FoodItem food) {
    return mockFoods.firstWhere(
      (item) => item.id == food.id,
      orElse: () => food,
    );
  }

  @override
  List<FoodItem> searchFoods(FoodSearchFilter filter) {
    final keyword = filter.query.trim().toLowerCase();
    return mockFoods
        .where(
          (food) =>
              keyword.isEmpty || food.name.toLowerCase().contains(keyword),
        )
        .map((food) => _withCategory(food, food.name == '마라탕' ? '국물' : ''))
        .toList();
  }

  @override
  FoodSearchOptions getFoodSearchOptions() {
    return const FoodSearchOptions(
      cuisineTypes: [
        RecommendationOption(code: 'KR', name: '한국'),
        RecommendationOption(code: 'CN', name: '중국'),
      ],
      categories: [RecommendationOption(code: 'SOUP', name: '국물')],
      tags: [RecommendationOption(code: 'SPICY', name: '매운맛')],
    );
  }

  FoodItem _withCategory(FoodItem food, String category) {
    return FoodItem(
      id: food.id,
      name: food.name,
      cuisineType: food.cuisineType,
      category: category,
      shortDescription: food.shortDescription,
      description: food.description,
      imageUrl: food.imageUrl,
      tags: food.tags,
      videos: food.videos,
      aiRecipe: food.aiRecipe,
    );
  }

  @override
  RecommendationPreferences getRecommendationPreferences() {
    return const RecommendationPreferences(
      cuisineTypes: [
        RecommendationOption(code: 'KR', name: '한식'),
        RecommendationOption(code: 'JP', name: '일식'),
        RecommendationOption(code: 'CN', name: '중식'),
        RecommendationOption(code: 'WEST', name: '양식'),
        RecommendationOption(code: 'SEA', name: '동남아식'),
        RecommendationOption(code: 'MX', name: '멕시칸'),
      ],
      categories: [
        RecommendationOption(code: 'SOUP', name: '국물'),
        RecommendationOption(code: 'RICE', name: '밥/덮밥'),
        RecommendationOption(code: 'MEAT', name: '고기'),
        RecommendationOption(code: 'SEAFOOD', name: '해산물'),
        RecommendationOption(code: 'NOODLES', name: '면'),
        RecommendationOption(code: 'SALAD', name: '샐러드'),
      ],
    );
  }

  @override
  List<FoodItem> getLikedFoods() => mockFoods.take(5).toList();

  @override
  void addLikedFood(FoodItem food) {}

  @override
  void removeLikedFood(FoodItem food) {}

  @override
  List<MukbangVideo> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) => food.videos;
}

class _WholeFoodSearchRepository implements FoodRepository {
  @override
  List<FoodItem> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) {
    return [mockFoods.first];
  }

  @override
  FoodItem getFoodDetail(FoodItem food) {
    return mockFoods.firstWhere(
      (item) => item.id == food.id,
      orElse: () => food,
    );
  }

  @override
  FutureOr<List<FoodItem>> searchFoods(FoodSearchFilter filter) {
    final keyword = filter.query.trim().toLowerCase();
    return mockFoods
        .where(
          (food) =>
              keyword.isEmpty || food.name.toLowerCase().contains(keyword),
        )
        .map((food) => _withCategory(food, food.name == '마라탕' ? '국물' : ''))
        .toList();
  }

  @override
  FoodSearchOptions getFoodSearchOptions() {
    return const FoodSearchOptions(
      cuisineTypes: [
        RecommendationOption(code: 'KR', name: '한국'),
        RecommendationOption(code: 'CN', name: '중국'),
      ],
      categories: [RecommendationOption(code: 'SOUP', name: '국물')],
      tags: [RecommendationOption(code: 'SPICY', name: '매운맛')],
    );
  }

  FoodItem _withCategory(FoodItem food, String category) {
    return FoodItem(
      id: food.id,
      name: food.name,
      cuisineType: food.cuisineType,
      category: category,
      shortDescription: food.shortDescription,
      description: food.description,
      imageUrl: food.imageUrl,
      tags: food.tags,
      videos: food.videos,
      aiRecipe: food.aiRecipe,
    );
  }

  @override
  RecommendationPreferences getRecommendationPreferences() {
    return const RecommendationPreferences(cuisineTypes: [], categories: []);
  }

  @override
  List<FoodItem> getLikedFoods() => const [];

  @override
  void addLikedFood(FoodItem food) {}

  @override
  void removeLikedFood(FoodItem food) {}

  @override
  FutureOr<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) => food.videos;
}

class _SearchFailureFoodRepository extends _WholeFoodSearchRepository {
  @override
  List<FoodItem> searchFoods(FoodSearchFilter filter) {
    throw const FoodApiException('검색 실패');
  }
}

class _DeferredSearchFoodRepository extends _WholeFoodSearchRepository {
  final Map<String, Completer<List<FoodItem>>> _searches = {};

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) {
    return (_searches[filter.query] ??= Completer<List<FoodItem>>()).future;
  }

  void completeSearch(String query, List<FoodItem> foods) {
    _searches[query]!.complete(foods);
  }

  void failSearch(String query, String message) {
    _searches[query]!.completeError(FoodApiException(message));
  }
}

class _DeferredMukbangFoodRepository extends _WholeFoodSearchRepository {
  final Map<SortOption, Completer<List<MukbangVideo>>> _requests = {};

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) {
    return (_requests[sortOption] ??= Completer<List<MukbangVideo>>()).future;
  }

  void complete(SortOption sortOption, List<MukbangVideo> videos) {
    _requests[sortOption]!.complete(videos);
  }
}

MukbangVideo _testMukbangVideo(String title) {
  return MukbangVideo(
    title: title,
    creator: '테스트 채널',
    uploadedAgo: '방금 전',
    likes: '1',
    views: '1',
    thumbnailUrl: 'https://example.com/video.jpg',
    videoUrl: 'https://example.com/video',
  );
}

class _CapturingAuthRepository implements AuthRepository {
  SignUpProfile? lastProfile;
  UpdateUserProfile? lastUpdatedProfile;

  @override
  Future<UserProfile?> restoreSession() async => null;

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) {
    throw UnimplementedError();
  }

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    lastProfile = profile;
    return UserProfile.signedIn(
      name: profile.name,
      gender: profile.gender,
      birthYear: profile.birthYear,
    );
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    lastUpdatedProfile = profile;
    return UserProfile.signedIn(
      name: profile.name,
      gender: profile.gender,
      birthYear: profile.birthYear,
    );
  }

  @override
  Future<MemberRecommendationPreferences> getRecommendationPreferences() async {
    return const MemberRecommendationPreferences(
      cuisineTypeCodes: ['KR'],
      categoryCodes: ['SOUP'],
    );
  }

  @override
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  ) async {
    return preferences;
  }

  @override
  Future<void> deleteAccount() async {}

  @override
  Future<void> signOut() async {}
}
