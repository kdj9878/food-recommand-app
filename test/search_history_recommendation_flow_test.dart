import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_recommendation_result.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_record.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/food_search_history_repository.dart';
import 'package:recommend_food_app/repositories/personalized_food_recommendation_repository.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('로그인 회원의 추천 및 확정 검색 선택 이벤트를 화면에서 연결', (tester) async {
    final repository = _SearchHistoryRecommendationRepository();
    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: repository,
        userProfile: const UserProfile.signedIn(),
      ),
    );
    await tester.pumpAndSettle();

    expect(repository.personalizedRecommendationCount, 1);
    await tester.tap(find.byType(FoodHeroCard).hitTestable());
    await tester.pumpAndSettle();
    expect(repository.recommendationExposureId, 'exposure-id');
    expect(repository.recommendationPosition, 0);

    await tester.tap(find.byTooltip('뒤로가기').first);
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();

    expect(repository.recordedSearchQuery, '마라');
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(repository.selectedSearchSessionId, 'search-session-id');
    expect(repository.searchSelectionPosition, 0);
  });
}

class _SearchHistoryRecommendationRepository extends TestFoodRepository
    implements
        PersonalizedFoodRecommendationRepository,
        FoodSearchHistoryRepository {
  int personalizedRecommendationCount = 0;
  String? recommendationExposureId;
  int? recommendationPosition;
  String? recordedSearchQuery;
  String? selectedSearchSessionId;
  int? searchSelectionPosition;

  @override
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    personalizedRecommendationCount += 1;
    return FoodRecommendationResult(
      foods: mockFoods,
      exposureId: 'exposure-id',
    );
  }

  @override
  Future<void> recordRecommendationSelection({
    required String exposureId,
    required String eventId,
    required String foodId,
    required int position,
  }) async {
    recommendationExposureId = exposureId;
    recommendationPosition = position;
  }

  @override
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  }) async {
    recordedSearchQuery = filter.query;
    return FoodSearchRecord(
      searchSessionId: 'search-session-id',
      duplicate: false,
      searchedAt: DateTime.utc(2026, 7, 29),
    );
  }

  @override
  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  }) async {
    selectedSearchSessionId = searchSessionId;
    searchSelectionPosition = position;
  }
}
