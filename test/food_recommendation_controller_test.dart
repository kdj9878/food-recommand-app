import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/food_recommendation_controller.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_recommendation_result.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/personalized_food_recommendation_repository.dart';

import 'helpers/test_food_repository.dart';

void main() {
  test('추천 목록을 10개로 제한하고 현재 위치를 관리', () async {
    final controller = FoodRecommendationController(
      foodRepository: const TestFoodRepository(),
      authRepository: const MockAuthRepository(),
    );

    await controller.load(isLoggedIn: false);

    expect(controller.foods.length, lessThanOrEqualTo(10));
    expect(controller.currentIndex, 0);
    expect(controller.moveNext(), mockFoods.length > 1);
    expect(controller.currentIndex, mockFoods.length > 1 ? 1 : 0);

    controller.dispose();
  });

  test('개인화 추천 응답의 노출 식별자를 목록과 함께 보관', () async {
    final controller = FoodRecommendationController(
      foodRepository: _PersonalizedFoodRepository(),
      authRepository: const MockAuthRepository(),
    );

    await controller.load(isLoggedIn: true);

    expect(controller.recommendationExposureId, 'exposure-id');
    expect(controller.foods, isNotEmpty);
    controller.dispose();
  });
}

class _PersonalizedFoodRepository extends TestFoodRepository
    implements PersonalizedFoodRecommendationRepository {
  @override
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    return FoodRecommendationResult(
      foods: mockFoods,
      exposureId: 'exposure-id',
    );
  }
}
