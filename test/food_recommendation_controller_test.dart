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
    final repository = _PersonalizedFoodRepository();
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );

    await controller.load(isLoggedIn: true);

    expect(controller.recommendationExposureId, 'exposure-id');
    expect(controller.foods, isNotEmpty);
    await controller.recordCurrentRecommendationSelection();
    await controller.recordCurrentRecommendationSelection();
    expect(repository.selectedExposureId, 'exposure-id');
    expect(repository.selectedPosition, 0);
    expect(repository.selectionCallCount, 1);
    controller.dispose();
  });

  test('추천 선택 전송 실패 후 같은 이벤트 ID로 재시도', () async {
    final repository = _PersonalizedFoodRepository()..failNextSelection = true;
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    await controller.load(isLoggedIn: true);

    await expectLater(
      controller.recordCurrentRecommendationSelection(),
      throwsStateError,
    );
    await controller.recordCurrentRecommendationSelection();

    expect(repository.selectionEventIds, hasLength(2));
    expect(repository.selectionEventIds.toSet(), hasLength(1));
    controller.dispose();
  });
}

class _PersonalizedFoodRepository extends TestFoodRepository
    implements PersonalizedFoodRecommendationRepository {
  String? selectedExposureId;
  int? selectedPosition;
  int selectionCallCount = 0;
  bool failNextSelection = false;
  final List<String> selectionEventIds = [];

  @override
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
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
    selectedExposureId = exposureId;
    selectedPosition = position;
    selectionCallCount += 1;
    selectionEventIds.add(eventId);
    if (failNextSelection) {
      failNextSelection = false;
      throw StateError('network failure');
    }
  }
}
