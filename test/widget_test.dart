import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_constants.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/auth_session.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/member_recommendation_preferences.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/models/recommendation_option.dart';
import 'package:recommend_food_app/models/recommendation_preferences.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/models/update_user_profile.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/liked_foods_screen.dart';
import 'package:recommend_food_app/screens/food_recommendation_screen.dart';
import 'package:recommend_food_app/screens/recommendation_list_settings_screen.dart';
import 'package:recommend_food_app/screens/settings_screen.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';
import 'package:recommend_food_app/widgets/auth_action_button.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

import 'helpers/test_food_repository.dart';

Finder findAppLogo() => find.image(const AssetImage(AppAssets.logo));

Future<void> acceptRequiredPrivacyConsent(WidgetTester tester) async {
  await tester.pumpAndSettle();
  if (find.text('선택 항목 동의').evaluate().isNotEmpty) {
    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();
    return;
  }
  await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
  await tester.pump();
  await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
  await tester.pump();
  await tester.tap(find.text('확인하고 계속하기'));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('상세 화면에서 돌아오면 기존 추천 위치를 유지', (tester) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: foodRepository,
        authRepository: _CapturingAuthRepository(),
        userProfile: const UserProfile.signedIn(name: '회원 이름'),
      ),
    );
    await tester.pumpAndSettle();

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(-320, 0),
      1200,
    );
    await tester.pumpAndSettle();
    expect(find.text('테스트 음식 2'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    final callsAfterOpeningDetail = foodRepository.callCount;

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(foodRepository.callCount, callsAfterOpeningDetail);
    expect(find.text('테스트 음식 2'), findsOneWidget);
  });

  testWidgets('상세 화면에서 가입하면 추천 화면의 프로필을 갱신', (tester) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _RecommendationOptionsFoodRepository()),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('서비스 이용 문서 확인'), findsOneWidget);
    expect(find.text('[선택] 검색·행동 이력 활용'), findsOneWidget);
    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('로그인'), findsNothing);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
    expect(find.text('메뉴 아이콘을 눌러주세요'), findsOneWidget);
  });

  testWidgets('로그아웃 상태이면 로그인 버튼과 공통 메뉴를 표시', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.text('로그인'), findsOneWidget);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('로그인 버튼을 누르면 즉시 로그인하지 않고 Google 로그인 모달을 표시', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsOneWidget);
    expect(find.text('Google로 계속하기'), findsOneWidget);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  for (final cancel in [true, false]) {
    testWidgets('비로그인 메뉴에는 업데이트만 표시하고 상단에서 로그인: 취소=$cancel', (tester) async {
      await tester.pumpWidget(
        const RecommendFoodApp(
          authRepository: MockAuthRepository(isRegistered: true),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('메뉴'));
      await tester.pumpAndSettle();
      expect(find.text('설정'), findsNothing);
      expect(find.text('로그아웃'), findsNothing);
      expect(find.text('업데이트 내역'), findsOneWidget);
      expect(find.text('로그인'), findsNothing);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      await tester.tap(find.text('로그인'));
      await tester.pumpAndSettle();
      expect(find.text('로그인이 필요합니다'), findsOneWidget);
      expect(find.text('업데이트 내역'), findsNothing);
      if (cancel) {
        tester.state<NavigatorState>(find.byType(Navigator)).pop();
        await tester.pumpAndSettle();
        await tester.tap(find.byTooltip('메뉴'));
        await tester.pumpAndSettle();
        expect(find.text('설정'), findsNothing);
        expect(find.text('로그인'), findsNothing);
        expect(find.text('업데이트 내역'), findsOneWidget);
      } else {
        await tester.tap(find.text('Google로 계속하기'));
        await tester.pumpAndSettle();
        expect(find.text('로그인'), findsNothing);
        await tester.tap(find.byTooltip('프로필 메뉴'));
        await tester.pumpAndSettle();
        expect(find.text('설정'), findsOneWidget);
        await tester.tap(find.text('로그아웃'));
        await tester.pumpAndSettle();
        await tester.tap(find.byTooltip('메뉴'));
        await tester.pumpAndSettle();
        expect(find.text('설정'), findsNothing);
        expect(find.text('업데이트 내역'), findsOneWidget);
        expect(find.text('로그아웃'), findsNothing);
        expect(find.text('로그인'), findsNothing);
      }
    });
  }

  testWidgets('등록되지 않은 Google 계정이면 별도 이름 입력 없이 가입', (tester) async {
    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: _RecommendationOptionsFoodRepository(
          likedFoods: const [],
        ),
      ),
    );

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsNothing);
    expect(find.text('이름'), findsNothing);
    expect(find.text('성별'), findsNothing);
    expect(find.text('출생 연도'), findsNothing);

    expect(find.text('서비스 이용 문서 확인'), findsOneWidget);
    expect(find.text('[선택] 검색·행동 이력 활용'), findsOneWidget);
    expect(find.text('회원가입'), findsNothing);
    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('회원가입'), findsNothing);
    expect(find.text('메뉴 아이콘을 눌러주세요'), findsOneWidget);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
    final profileSpotlight = tester.getRect(
      find.byKey(const ValueKey('featureCoachSpotlight')),
    );
    final skipButton = tester.getRect(find.widgetWithText(TextButton, '건너뛰기'));
    expect(skipButton.top, greaterThan(profileSpotlight.bottom));

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('설정 버튼을 눌러주세요'), findsOneWidget);
    expect(find.text('메뉴 아이콘을 눌러주세요'), findsNothing);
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

    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsNothing);
    expect(find.text('검색 이력 활용 여부를 선택해 주세요'), findsNothing);
    expect(find.text('추천 음식 리스트 설정'), findsNothing);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
    expect(find.text('메뉴 아이콘을 눌러주세요'), findsNothing);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);

    expect(find.text('좋아요 한 음식은 여기에서 모아볼 수 있어요'), findsOneWidget);
    expect(
      tester.getCenter(find.byKey(const ValueKey('featureCoachSpotlight'))),
      tester.getCenter(find.byTooltip('좋아요 한 음식')),
    );
    await tester.tap(find.byTooltip('좋아요 한 음식'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식'), findsOneWidget);
    expect(find.text('좋아요 한 음식이 없습니다.'), findsOneWidget);
    expect(find.text('음식 상세 화면에서 하트를 눌러 추가해 보세요.'), findsOneWidget);
    expect(find.text('좋아요 음식으로 룰렛을 돌려보세요'), findsNothing);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('메뉴'), findsOneWidget);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
  });

  testWidgets('좋아요 음식 버튼 안내를 건너뛰면 화면 이동 없이 완료', (tester) async {
    tester.view.physicalSize = const Size(393, 852);
    tester.view.devicePixelRatio = 1;
    tester.view.padding = const FakeViewPadding(top: 62, bottom: 34);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPadding);

    await tester.pumpWidget(
      const RecommendFoodApp(
        userProfile: UserProfile.signedIn(name: '회원 이름'),
        showLikedFoodsButtonTutorial: true,
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식은 여기에서 모아볼 수 있어요'), findsOneWidget);
    final heart = tester.getRect(find.byTooltip('좋아요 한 음식'));
    final skip = tester.getRect(find.widgetWithText(TextButton, '건너뛰기'));
    expect(skip.top, heart.bottom + 4 + 12);
    expect(skip.right, heart.right + 4);
    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식은 여기에서 모아볼 수 있어요'), findsNothing);
    expect(find.byKey(const ValueKey('likedFoodList')), findsNothing);
  });

  testWidgets('등록된 Google 계정이면 필수 문서 화면 없이 추천 화면을 표시', (tester) async {
    const authRepository = MockAuthRepository(isRegistered: true);
    await tester.pumpWidget(RecommendFoodApp(authRepository: authRepository));

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('서비스 이용 문서 확인'), findsNothing);
    expect(find.text('회원가입'), findsNothing);
    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('내 취향에 맞는 추천 음식 리스트를 만들어보세요'), findsNothing);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('기존 동의가 유효한 Google 회원은 동의 화면 없이 로그인', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(
        authRepository: MockAuthRepository(isRegistered: true),
      ),
    );

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('서비스 이용 문서 확인'), findsNothing);
    expect(find.text('회원가입'), findsNothing);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('중요 약관이 변경된 기존 회원은 재동의 후 로그인', (tester) async {
    final authRepository = _RequiredReconsentAuthRepository();
    await tester.pumpWidget(RecommendFoodApp(authRepository: authRepository));

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('중요 약관 변경 안내'), findsOneWidget);
    expect(find.byIcon(Icons.menu_rounded), findsNothing);

    await tester.tap(
      find.byKey(const Key('required-reconsent-important-terms')),
    );
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(authRepository.agreedDocumentIds, ['important-terms']);
    expect(find.text('중요 약관 변경 안내'), findsNothing);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('중요 약관 재동의를 거부하면 로그인 세션을 종료', (tester) async {
    final authRepository = _RequiredReconsentAuthRepository();
    await tester.pumpWidget(RecommendFoodApp(authRepository: authRepository));

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('logout-without-reconsent')));
    await tester.pumpAndSettle();

    expect(authRepository.signOutCount, 1);
    expect(find.text('중요 약관 변경 안내'), findsNothing);
    expect(find.text('로그인'), findsOneWidget);
  });

  testWidgets('신규 회원은 직접 선택한 필수 문서 ID로만 가입', (tester) async {
    final authRepository = _NewMemberConsentAuthRepository();
    await tester.pumpWidget(RecommendFoodApp(authRepository: authRepository));

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('서비스 이용 문서 확인'), findsOneWidget);
    expect(authRepository.signUpProfile, isNull);

    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(authRepository.signUpProfile?.requiredConsentDocumentIds, [
      'mock-service-terms-v1',
      'mock-privacy-policy-v1',
    ]);
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('추천 설정 튜토리얼을 건너뛰면 완료 처리', (tester) async {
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

  testWidgets('추천 설정 저장 후 온보딩을 한 번만 완료 처리', (tester) async {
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
    expect(find.text('검색 이력 활용 여부를 선택해 주세요'), findsNothing);
    expect(find.text('추천 음식 리스트 설정'), findsNothing);
  });

  testWidgets('일반 추천 설정 변경은 온보딩 완료 콜백을 실행하지 않음', (tester) async {
    var completionCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: _RecommendationOptionsFoodRepository(),
          authRepository: const MockAuthRepository(isRegistered: true),
          userProfile: const UserProfile.signedIn(),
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
    await tester.tap(find.widgetWithText(FilledButton, '저장'));
    await tester.pumpAndSettle();

    expect(completionCount, 0);
    expect(find.text('설정'), findsOneWidget);
  });

  testWidgets('추천 설정을 선택하고 돌아가면 온보딩을 완료', (tester) async {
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

    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    expect(completionCount, 1);
    expect(find.text('추천 음식 리스트 설정을 눌러주세요'), findsNothing);
    expect(find.text('검색 이력 활용 여부를 선택해 주세요'), findsNothing);
    expect(find.text('추천 음식 리스트 설정'), findsNothing);
  });

  testWidgets('추천 설정을 선택하지 않고 돌아가면 튜토리얼을 유지', (tester) async {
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

  testWidgets('로그인 상태이면 메뉴 아이콘을 표시', (tester) async {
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
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
  });

  testWidgets('메뉴 아이콘을 누르면 프로필 메뉴를 표시', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('회원 이름'), findsNothing);
    expect(find.text('좋아요 한 음식'), findsNothing);
    expect(find.text('설정'), findsOneWidget);
    expect(find.text('Crashlytics 테스트'), findsOneWidget);
    expect(find.text('로그아웃'), findsOneWidget);
  });

  testWidgets('Crashlytics 테스트 충돌 전에 확인 창을 표시', (tester) async {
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

  testWidgets('프로필 메뉴에서 설정 화면을 표시', (tester) async {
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

    expect(find.text('프로필 변경'), findsNothing);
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

    expect(find.text('프로필 변경'), findsNothing);
    expect(find.text('추천받을 음식의 요리 유형'), findsNothing);
  });

  for (final systemBack in [false, true]) {
    testWidgets('설정에서 ${systemBack ? '시스템' : '상단'} 뒤로 가기를 누르면 메뉴로 복귀', (
      tester,
    ) async {
      await tester.pumpWidget(
        const RecommendFoodApp(
          userProfile: UserProfile.signedIn(name: '회원 이름'),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('프로필 메뉴'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('설정'));
      await tester.pumpAndSettle();

      if (systemBack) {
        await tester.binding.handlePopRoute();
      } else {
        await tester.tap(find.byType(BackButton));
      }
      await tester.pumpAndSettle();

      expect(find.text('메뉴'), findsOneWidget);
      expect(find.text('로그아웃'), findsOneWidget);
      expect(find.byType(SettingsScreen), findsNothing);
      expect(find.byType(FoodHeroCard).hitTestable(), findsNothing);

      // 복귀한 메뉴에서 설정 재진입과 로그아웃 동작 확인
      await tester.tap(find.text('설정'));
      await tester.pumpAndSettle();
      expect(find.byType(SettingsScreen), findsOneWidget);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      await tester.tap(find.text('로그아웃'));
      await tester.pumpAndSettle();
      expect(find.text('로그인'), findsOneWidget);
      expect(find.text('메뉴'), findsNothing);
    });
  }

  testWidgets('설정에서 계정을 삭제하면 로그아웃 상태로 전환', (tester) async {
    final processingConsent = PersonalDataProcessingConsentService.instance;
    await processingConsent.reset();
    await processingConsent.applyDecision(ConsentType.personalizedAds, true);
    await processingConsent.applyDecision(ConsentType.crashDiagnostics, true);
    addTearDown(processingConsent.reset);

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
    expect(find.byIcon(Icons.menu_rounded), findsOneWidget);
    expect(processingConsent.personalizedAdsAllowed, isFalse);
    expect(processingConsent.createAdRequest().nonPersonalizedAds, isTrue);
    expect(processingConsent.crashDiagnosticsAllowed, isFalse);
  });

  testWidgets('좋아요 음식 화면을 열고 좋아요 음식을 삭제', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(userProfile: UserProfile.signedIn(name: '회원 이름')),
    );

    await tester.tap(find.byTooltip('좋아요 한 음식'));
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

  testWidgets('좋아요 음식이 두 개 이상이면 룰렛 화면을 표시', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(
        userProfile: UserProfile.signedIn(name: '회원 이름'),
        showRouletteTutorial: true,
      ),
    );

    await tester.tap(find.byTooltip('좋아요 한 음식'));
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

  testWidgets('좋아요 음식 없이 룰렛을 선택하면 좋아요 안내를 표시', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: LikedFoodsScreen(
          foodRepository: _EmptyLikedFoodsRepository(),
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
    expect(find.text('좋아요 한 음식을 더 추가해 주세요'), findsOneWidget);
    expect(find.text('룰렛을 돌리려면 좋아요 한 음식이 2개 이상 필요해요.'), findsOneWidget);
  });

  testWidgets('왼쪽 스와이프는 다음 음식, 오른쪽 스와이프는 이전 음식으로 이동', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(-320, 0),
      1200,
    );
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(320, 0),
      1200,
    );
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsOneWidget);
  });

  testWidgets('손가락을 누른 상태에서 다음·이전 음식을 표시하고 느린 드래그로 이동', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();

    for (final direction in [-1.0, 1.0]) {
      final currentName = direction < 0 ? '김치찌개' : '마라탕';
      final adjacentName = direction < 0 ? '마라탕' : '김치찌개';
      final origin = tester.getCenter(find.byType(FoodHeroCard).hitTestable());
      final adjacentBeforeDrag = find.ancestor(
        of: find.text(adjacentName),
        matching: find.byType(FoodHeroCard),
      );
      final pageDistance = (tester.getCenter(adjacentBeforeDrag).dx - origin.dx)
          .abs();
      final gesture = await tester.startGesture(
        tester.getCenter(find.byType(FoodHeroCard).hitTestable()),
      );
      await gesture.moveBy(Offset(direction * 25, 0));
      await gesture.moveBy(Offset(direction * 250, 0));
      await tester.pump(const Duration(seconds: 2));

      expect(find.text(currentName), findsOneWidget);
      expect(find.text(adjacentName), findsOneWidget);
      final current = find.ancestor(
        of: find.text(currentName),
        matching: find.byType(FoodHeroCard),
      );
      final adjacent = find.ancestor(
        of: find.text(adjacentName),
        matching: find.byType(FoodHeroCard),
      );
      expect(tester.getCenter(current).dx - origin.dx, direction * 250);
      expect(
        (tester.getCenter(adjacent).dx - tester.getCenter(current).dx).abs(),
        closeTo(pageDistance, 0.1),
      );

      await gesture.up();
      await tester.pumpAndSettle();
      expect(find.text(adjacentName), findsOneWidget);
      expect(
        find.descendant(
          of: find.byType(FoodHeroCard).hitTestable(),
          matching: find.text(currentName),
        ),
        findsNothing,
      );
    }
  });

  testWidgets('복귀 드래그는 안내를 유지하고 전환 완료 후에만 튜토리얼 진행', (tester) async {
    var dismissed = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: FoodRecommendationScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: MockAuthRepository(),
          showGestureHint: true,
          onGestureHintDismissed: () => dismissed++,
          showCoreTutorial: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(FoodHeroCard).hitTestable()),
    );
    await gesture.moveBy(const Offset(-25, 0));
    await gesture.moveBy(const Offset(-50, 0));
    await tester.pump(const Duration(seconds: 2));
    await gesture.up();
    await tester.pumpAndSettle();
    expect(find.text('카드를 좌우로 밀어보세요'), findsOneWidget);
    expect(dismissed, 0);
    expect(find.text('김치찌개'), findsOneWidget);

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(-320, 0),
      1200,
    );
    await tester.pump();
    expect(find.text('카드를 좌우로 밀어보세요'), findsOneWidget);
    expect(dismissed, 0);
    await tester.pumpAndSettle();
    expect(find.text('추천 카드를 눌러보세요'), findsOneWidget);
    expect(find.text('마라탕'), findsOneWidget);
    expect(dismissed, 1);
  });

  testWidgets('추천 음식은 10개로 제한하고 양쪽 끝에서 목록을 초기화', (tester) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));
    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 1);
    expect(find.text('테스트 음식 1'), findsOneWidget);

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(320, 0),
      1200,
    );
    await tester.pump();

    for (
      var frame = 0;
      frame < 20 && find.text('추천 리스트를 다시 불러오는 중').evaluate().isEmpty;
      frame++
    ) {
      await tester.pump(const Duration(milliseconds: 20));
    }

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 2);
    expect(find.text('테스트 음식 1'), findsOneWidget);

    for (var index = 0; index < 9; index++) {
      await tester.fling(
        find.byType(FoodHeroCard).hitTestable(),
        const Offset(-320, 0),
        1200,
      );
      await tester.pumpAndSettle();
    }

    expect(find.text('테스트 음식 10'), findsOneWidget);
    expect(find.text('테스트 음식 11'), findsNothing);

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(-320, 0),
      1200,
    );
    await tester.pump();

    for (
      var frame = 0;
      frame < 20 && find.text('추천 리스트를 다시 불러오는 중').evaluate().isEmpty;
      frame++
    ) {
      await tester.pump(const Duration(milliseconds: 20));
    }

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 3);
    expect(find.text('테스트 음식 1'), findsOneWidget);
  });

  testWidgets('로그인 사용자의 추천에는 회원 추천 설정을 사용', (tester) async {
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
  @override
  Future<int> countFoods(FoodSearchFilter filter) async =>
      (await searchFoods(filter)).length;

  int callCount = 0;
  int detailCallCount = 0;
  RecommendationFilter? lastFilter;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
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
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    detailCallCount += 1;
    final foods = await getRecommendedFoods();
    return foods.firstWhere((item) => item.id == food.id);
  }

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
    final query = filter.query;
    final foods = await getRecommendedFoods();
    return foods.where((food) => food.name.contains(query)).toList();
  }

  @override
  Future<FoodSearchOptions> getFoodSearchOptions() async {
    return const FoodSearchOptions(cuisineTypes: [], categories: [], tags: []);
  }

  @override
  Future<List<FoodItem>> getLikedFoods() async {
    final foods = await getRecommendedFoods();
    return foods.take(5).toList();
  }

  @override
  Future<RecommendationPreferences> getRecommendationPreferences() async {
    return const RecommendationPreferences(
      cuisineTypes: [RecommendationOption(code: 'KR', name: '한식')],
      categories: [RecommendationOption(code: 'SOUP', name: '국물')],
    );
  }

  @override
  Future<void> addLikedFood(FoodItem food) async {}

  @override
  Future<void> removeLikedFood(FoodItem food) async {}

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) async => food.videos;
}

class _RecommendationOptionsFoodRepository implements FoodRepository {
  @override
  Future<int> countFoods(FoodSearchFilter filter) async =>
      (await searchFoods(filter)).length;

  /// 추천 옵션 테스트 저장소를 생성.
  _RecommendationOptionsFoodRepository({List<FoodItem>? likedFoods})
    : _likedFoods = likedFoods ?? mockFoods.take(5).toList();

  final List<FoodItem> _likedFoods;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    return mockFoods;
  }

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    return mockFoods.firstWhere(
      (item) => item.id == food.id,
      orElse: () => food,
    );
  }

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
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
  Future<FoodSearchOptions> getFoodSearchOptions() async {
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
  Future<RecommendationPreferences> getRecommendationPreferences() async {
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
  Future<List<FoodItem>> getLikedFoods() async => _likedFoods;

  @override
  Future<void> addLikedFood(FoodItem food) async {}

  @override
  Future<void> removeLikedFood(FoodItem food) async {}

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) async => food.videos;
}

class _EmptyLikedFoodsRepository extends TestFoodRepository {
  @override
  Future<List<FoodItem>> getLikedFoods() async => const [];
}

class _CapturingAuthRepository implements AuthRepository {
  SignUpProfile? lastProfile;
  UpdateUserProfile? lastUpdatedProfile;

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) async => currentProfile;

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async => const [];

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async => const [];

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {}

  @override
  Future<List<OptionalConsent>> getOptionalConsents() async => const [];

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
    String? presentationLanguage,
  }) {
    throw UnimplementedError();
  }

  @override
  Future<UserProfile?> restoreSession() async => null;

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) {
    throw UnimplementedError();
  }

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    lastProfile = profile;
    return const UserProfile.signedIn();
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    lastUpdatedProfile = profile;
    return UserProfile.signedIn(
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

class _RequiredReconsentAuthRepository extends MockAuthRepository {
  _RequiredReconsentAuthRepository() : super(isRegistered: true);

  List<String>? agreedDocumentIds;
  bool _pending = true;
  int signOutCount = 0;

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async => _pending
      ? [
          ConsentDocument(
            id: 'important-terms',
            type: ConsentType.serviceTerms,
            version: '2026-09-01',
            title: '서비스 이용약관',
            required: true,
            effectiveAt: DateTime.utc(2026, 9),
            contentUrl: Uri.parse(
              'https://meochuri.xyz/legal/terms/2026-09-01',
            ),
          ),
        ]
      : const [];

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {
    agreedDocumentIds = documentIds.toList(growable: false);
    _pending = false;
  }

  @override
  Future<void> signOut() async {
    signOutCount += 1;
  }
}

class _NewMemberConsentAuthRepository extends MockAuthRepository {
  _NewMemberConsentAuthRepository() : super(isRegistered: false);

  SignUpProfile? signUpProfile;

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    signUpProfile = profile;
    return const UserProfile.signedIn();
  }
}
