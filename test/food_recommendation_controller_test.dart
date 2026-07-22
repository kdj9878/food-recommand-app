import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/food_recommendation_controller.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';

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
}
