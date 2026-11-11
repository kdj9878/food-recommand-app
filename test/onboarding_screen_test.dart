import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/services/onboarding_progress_store.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

void main() {
  for (final size in [const Size(390, 844), const Size(320, 568)]) {
    testWidgets('온보딩이 일반 화면의 카드 크기를 유지하고 강조 영역이 실제 카드와 일치: $size', (
      tester,
    ) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      tester.view.padding = const FakeViewPadding(top: 59, bottom: 34);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPadding);

      await tester.pumpWidget(
        RecommendFoodApp(
          onboardingProgressStore: _FakeOnboardingProgressStore(),
          showOnboarding: false,
        ),
      );
      await tester.pumpAndSettle();
      final normalCard = tester.getRect(
        find.byType(FoodHeroCard).hitTestable(),
      );
      await tester.pumpWidget(const SizedBox.shrink());

      await tester.pumpWidget(
        RecommendFoodApp(
          onboardingProgressStore: _FakeOnboardingProgressStore(),
          showOnboarding: true,
        ),
      );
      await tester.pumpAndSettle();

      void expectCardSpotlight() {
        final card = tester.getRect(find.byType(FoodHeroCard).hitTestable());
        final spotlight = tester.getRect(
          find.byKey(const ValueKey('featureCoachSpotlight')),
        );
        final message = tester.getRect(
          find.byKey(const ValueKey('featureCoachMessage')),
        );
        expect(spotlight, card);
        expect(
          tester.getRect(find.widgetWithText(TextButton, '건너뛰기')).right,
          spotlight.right,
        );
        expect(spotlight.width, lessThan(size.width - 50));
        expect(card, normalCard);
        expect(message.bottom, lessThanOrEqualTo(size.height - 34));
        expect(tester.takeException(), isNull);
      }

      expectCardSpotlight();
      await tester.fling(
        find.byType(FoodHeroCard).hitTestable(),
        const Offset(-300, 0),
        1200,
      );
      await tester.pumpAndSettle();
      expect(find.text('추천 카드를 눌러보세요'), findsOneWidget);
      expectCardSpotlight();

      tester.view.physicalSize = Size(size.width, size.height + 100);
      await tester.pumpAndSettle();
      final resizedCard = tester.getRect(
        find.byType(FoodHeroCard).hitTestable(),
      );
      expect(
        tester.getRect(find.byKey(const ValueKey('featureCoachSpotlight'))),
        resizedCard,
      );
      expect(resizedCard.topLeft, normalCard.topLeft);
      expect(resizedCard.width, normalCard.width);
      expect(resizedCard.height, normalCard.height + 100);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('실제 추천 화면에서 핵심 사용법을 순서대로 안내', (tester) async {
    final progressStore = _FakeOnboardingProgressStore();
    await tester.pumpWidget(
      RecommendFoodApp(
        onboardingProgressStore: progressStore,
        showOnboarding: true,
        showLikeTutorial: true,
      ),
    );
    await tester.pump();

    expect(find.text('카드를 좌우로 밀어보세요'), findsOneWidget);
    expect(find.text('건너뛰기'), findsOneWidget);
    await tester.pumpAndSettle();
    final skipTopRight = tester.getTopRight(find.text('건너뛰기'));
    expect(skipTopRight.dx, greaterThan(700));
    final skipBottom = tester.getBottomRight(find.text('건너뛰기')).dy;
    final cardTop = tester
        .getTopLeft(find.byType(FoodHeroCard).hitTestable())
        .dy;
    expect(skipBottom, lessThan(cardTop));

    await tester.fling(
      find.byType(FoodHeroCard).hitTestable(),
      const Offset(-300, 0),
      1200,
    );
    await tester.pumpAndSettle();
    expect(find.text('추천 카드를 눌러보세요'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    expect(find.text('상세 탭을 직접 눌러보세요'), findsOneWidget);

    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();
    expect(find.text('하트를 눌러 마음에 드는 음식을 저장해보세요'), findsOneWidget);

    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();
    expect(progressStore.likeTutorialCompleted, isTrue);
    expect(find.text('Google로 계속하기'), findsOneWidget);

    await tester.tapAt(const Offset(20, 20));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(find.text('검색 버튼을 눌러 원하는 음식을 찾아보세요'), findsOneWidget);
    await tester.pump();
    final searchCenter = tester.getCenter(find.byTooltip('음식 검색'));
    final spotlightCenter = tester.getCenter(
      find.byKey(const ValueKey('featureCoachSpotlight')),
    );
    expect(spotlightCenter, searchCenter);

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    expect(progressStore.onboardingCompleted, isFalse);
    expect(find.byType(TextField), findsOneWidget);

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(find.text('로그인하면 이런 기능을 쓸 수 있어요'), findsOneWidget);
    expect(find.text('좋아요 음식 룰렛'), findsOneWidget);
    expect(find.text('좋아요 한 음식들을 후보로 룰렛을 돌려 오늘 먹을 메뉴를 골라보세요.'), findsOneWidget);
    expect(find.text('로그인 / 회원가입'), findsOneWidget);
    expect(find.text('건너뛰기'), findsNothing);
    expect(find.byKey(const ValueKey('featureCoachSpotlight')), findsNothing);
    expect(progressStore.onboardingCompleted, isFalse);

    await tester.ensureVisible(find.text('나중에 할게요'));
    await tester.tap(find.text('나중에 할게요'));
    await tester.pumpAndSettle();

    expect(find.text('로그인하면 이런 기능을 쓸 수 있어요'), findsNothing);
    expect(progressStore.onboardingCompleted, isTrue);
  });

  testWidgets('건너뛰기를 누르면 각 튜토리얼의 다음 단계로 이동', (tester) async {
    final progressStore = _FakeOnboardingProgressStore();
    await tester.pumpWidget(
      RecommendFoodApp(
        onboardingProgressStore: progressStore,
        showOnboarding: true,
        showLikeTutorial: true,
      ),
    );
    await tester.pump();

    expect(find.text('카드를 좌우로 밀어보세요'), findsOneWidget);
    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(find.text('카드를 좌우로 밀어보세요'), findsNothing);
    expect(find.text('추천 카드를 눌러보세요'), findsOneWidget);
    expect(progressStore.onboardingCompleted, isFalse);

    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(find.text('상세 탭을 직접 눌러보세요'), findsOneWidget);
    expect(find.text('하트를 눌러 마음에 드는 음식을 저장해보세요'), findsNothing);
    expect(progressStore.onboardingCompleted, isFalse);

    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(find.text('상세 탭을 직접 눌러보세요'), findsNothing);
    expect(find.text('하트를 눌러 마음에 드는 음식을 저장해보세요'), findsOneWidget);
    expect(progressStore.onboardingCompleted, isFalse);

    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(progressStore.likeTutorialCompleted, isTrue);
    expect(find.text('하트를 눌러 마음에 드는 음식을 저장해보세요'), findsNothing);

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();

    expect(find.text('검색 버튼을 눌러 원하는 음식을 찾아보세요'), findsOneWidget);
    await tester.tap(find.text('건너뛰기'));
    await tester.pumpAndSettle();

    expect(find.text('검색 버튼을 눌러 원하는 음식을 찾아보세요'), findsNothing);
    expect(find.text('로그인하면 이런 기능을 쓸 수 있어요'), findsOneWidget);
    expect(progressStore.onboardingCompleted, isFalse);

    await tester.ensureVisible(find.text('나중에 할게요'));
    await tester.tap(find.text('나중에 할게요'));
    await tester.pumpAndSettle();

    expect(progressStore.onboardingCompleted, isTrue);
  });
}

class _FakeOnboardingProgressStore implements OnboardingProgressStore {
  bool onboardingCompleted = false;
  bool gestureHintCompleted = false;
  bool likeTutorialCompleted = false;
  bool rouletteTutorialCompleted = false;
  bool likedFoodsButtonTutorialPending = false;

  @override
  Future<void> completeGestureHint() async {
    gestureHintCompleted = true;
  }

  @override
  Future<void> completeLikeTutorial() async {
    likeTutorialCompleted = true;
  }

  @override
  /// 좋아요 음식 버튼 안내 예약을 해제.
  Future<void> completeLikedFoodsButtonTutorial() async {
    likedFoodsButtonTutorialPending = false;
  }

  @override
  Future<void> completeOnboarding() async {
    onboardingCompleted = true;
  }

  @override
  Future<void> completeRouletteTutorial() async {
    rouletteTutorialCompleted = true;
  }

  @override
  Future<void> scheduleRouletteTutorial() async {
    rouletteTutorialCompleted = false;
  }

  @override
  /// 좋아요 음식 버튼 안내를 예약.
  Future<void> scheduleLikedFoodsButtonTutorial() async {
    likedFoodsButtonTutorialPending = true;
  }

  @override
  Future<bool> shouldShowGestureHint() async => !gestureHintCompleted;

  @override
  Future<bool> shouldShowLikeTutorial() async => !likeTutorialCompleted;

  @override
  Future<bool> shouldShowOnboarding() async => !onboardingCompleted;

  @override
  /// 좋아요 음식 버튼 안내 예약 여부를 반환.
  Future<bool> shouldShowLikedFoodsButtonTutorial() async =>
      likedFoodsButtonTutorialPending;

  @override
  Future<bool> shouldShowRouletteTutorial() async => !rouletteTutorialCompleted;
}
