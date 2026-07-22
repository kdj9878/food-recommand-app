import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';

import 'helpers/deferred_food_repository.dart';
import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('opens dedicated food search screen and selects result', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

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
    expect(find.text('마라탕'), findsNothing);

    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(find.text('마라탕'), findsOneWidget);
    expect(find.text('설명'), findsOneWidget);
  });

  testWidgets('dedicated search uses whole food search results', (
    tester,
  ) async {
    await tester.pumpWidget(
      const RecommendFoodApp(foodRepository: TestFoodRepository()),
    );

    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('마라탕'), findsNothing);

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 240));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);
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
    final foodRepository = DeferredSearchFoodRepository();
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
}

class _SearchFailureFoodRepository extends TestFoodRepository {
  @override
  List<FoodItem> searchFoods(FoodSearchFilter filter) {
    throw const FoodApiException('검색 실패');
  }
}
