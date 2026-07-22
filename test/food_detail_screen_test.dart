import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

import 'helpers/deferred_food_repository.dart';
import 'helpers/test_food_factory.dart';
import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('shows food detail tabs and recipe', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('AI 간단 레시피'), findsOneWidget);

    await tester.tap(find.text('AI 간단 레시피'));
    await tester.pumpAndSettle();
    expect(find.text('김치찌개 AI 간단 레시피'), findsOneWidget);
    expect(find.text('필요한 재료'), findsOneWidget);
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

  testWidgets('opens food detail by loading selected food detail', (
    tester,
  ) async {
    final foodRepository = _CountingDetailFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(foodRepository.detailCallCount, 1);
    expect(find.text('테스트 상세 설명'), findsOneWidget);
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
    final foodRepository = DeferredMukbangFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));
    await tester.tap(find.byType(FoodHeroCard));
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
}

class _CountingDetailFoodRepository extends TestFoodRepository {
  int detailCallCount = 0;

  @override
  FoodItem getFoodDetail(FoodItem food) {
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
