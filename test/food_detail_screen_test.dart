import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

import 'helpers/deferred_food_repository.dart';
import 'helpers/test_food_factory.dart';
import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('음식 상세 탭과 레시피를 표시', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('AI 간단 레시피'), findsOneWidget);

    await tester.tap(find.text('AI 간단 레시피'));
    await tester.pumpAndSettle();
    expect(find.text('김치찌개 AI 간단 레시피'), findsOneWidget);
    expect(find.text('필요한 재료'), findsOneWidget);
  });

  testWidgets('비회원이 좋아요 버튼을 누르면 Google 로그인 모달을 표시', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsOneWidget);
    expect(find.text('Google로 계속하기'), findsOneWidget);
  });

  testWidgets('상세 화면에서 기존 회원 로그인 후 요청한 좋아요를 완료', (tester) async {
    final foodRepository = _CountingLikeFoodRepository();
    await tester.pumpWidget(
      RecommendFoodApp(
        authRepository: const MockAuthRepository(isRegistered: true),
        foodRepository: foodRepository,
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsNothing);
    expect(foodRepository.addLikeCount, 1);
    expect(find.byIcon(Icons.favorite_rounded), findsOneWidget);

    await tester.tap(find.byTooltip('뒤로가기'));
    await tester.pumpAndSettle();
    expect(find.byTooltip('좋아요 한 음식'), findsOneWidget);
  });

  testWidgets(
    '상세 로그인 후 시스템 뒤로가기에도 회원 상태 유지',
    (tester) async {
      await tester.pumpWidget(
        RecommendFoodApp(
          authRepository: const MockAuthRepository(isRegistered: true),
          foodRepository: _CountingLikeFoodRepository(),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byType(FoodHeroCard).hitTestable());
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('음식 좋아요'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Google로 계속하기'));
      await tester.pumpAndSettle();

      if (debugDefaultTargetPlatformOverride == TargetPlatform.iOS) {
        await tester.dragFrom(const Offset(1, 300), const Offset(600, 0));
      } else {
        await tester.binding.handlePopRoute();
      }
      await tester.pumpAndSettle();

      expect(find.text('AI 간단 레시피'), findsNothing);
      expect(find.byTooltip('좋아요 한 음식'), findsOneWidget);
    },
    variant: TargetPlatformVariant({
      TargetPlatform.android,
      TargetPlatform.iOS,
    }),
  );

  testWidgets('게스트가 로그인 없이 시스템 뒤로가기로 돌아오면 게스트 상태 유지', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.text('AI 간단 레시피'), findsNothing);
    expect(find.byTooltip('좋아요 한 음식'), findsNothing);
  });

  testWidgets('선택한 음식의 상세 정보를 불러와 상세 화면을 표시', (tester) async {
    final foodRepository = _CountingDetailFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();

    expect(foodRepository.detailCallCount, 1);
    expect(find.text('테스트 상세 설명'), findsOneWidget);
  });

  testWidgets('먹방 영상 탭에 백엔드 정렬 옵션을 표시', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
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

  testWidgets('이전 영상 응답이 최신 정렬 결과를 덮어쓰지 않음', (tester) async {
    final foodRepository = DeferredMukbangFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    await tester.tap(find.text('추천순'));
    await tester.pump();

    foodRepository.complete(SortOption.likes, [
      createTestMukbangVideo('최신 정렬 결과'),
    ]);
    await tester.pump();
    expect(find.text('최신 정렬 결과'), findsOneWidget);

    foodRepository.complete(SortOption.latest, [
      createTestMukbangVideo('이전 정렬 결과'),
    ]);
    await tester.pump();
    expect(find.text('최신 정렬 결과'), findsOneWidget);
    expect(find.text('이전 정렬 결과'), findsNothing);
  });

  testWidgets('목록 끝까지 스크롤하면 먹방 영상을 추가로 불러옴', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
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
}

class _CountingDetailFoodRepository extends TestFoodRepository {
  int detailCallCount = 0;

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    detailCallCount += 1;
    return FoodItem(
      id: food.id,
      name: food.name,
      cuisineType: food.cuisineType,
      shortDescription: food.shortDescription,
      description: '테스트 상세 설명',
      imageUrl: food.imageUrl,
      tags: food.tags,
      videos: food.videos,
      aiRecipe: food.aiRecipe,
    );
  }
}

class _CountingLikeFoodRepository extends TestFoodRepository {
  int addLikeCount = 0;

  @override
  Future<List<FoodItem>> getLikedFoods() async => const [];

  @override
  Future<void> addLikedFood(FoodItem food) async {
    addLikeCount += 1;
  }
}
