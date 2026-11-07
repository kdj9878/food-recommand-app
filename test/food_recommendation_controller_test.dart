import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/food_recommendation_controller.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_recommendation_result.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/history_usage_consent.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/personalized_food_recommendation_repository.dart';
import 'package:recommend_food_app/repositories/history_usage_consent_repository.dart';

import 'helpers/test_food_repository.dart';

void main() {
  test('예상하지 못한 추천 오류는 원문을 숨기고 재시도 성공 시 오류 초기화', () async {
    final repository = _RecoveringFoodRepository();
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);

    await controller.load(isLoggedIn: false);
    expect(controller.errorMessage, '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
    expect(controller.isLoading, isFalse);
    expect(controller.hasFoods, isFalse);

    await controller.load(isLoggedIn: false);
    expect(controller.errorMessage, isNull);
    expect(controller.hasFoods, isTrue);
  });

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

  test('미동의 회원도 저장한 추천 음식 리스트 설정을 최우선 조건으로 사용', () async {
    final repository = _PersonalizedFoodRepository(exposureId: null);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: _NoConsentAuthRepository(),
    );

    await controller.load(isLoggedIn: true);
    await controller.recordCurrentRecommendationSelection();

    expect(controller.historyUsageConsented, isFalse);
    expect(controller.recommendationExposureId, isNull);
    expect(repository.personalizedCallCount, 1);
    expect(repository.commonCallCount, 0);
    expect(repository.selectionCallCount, 0);
    expect(repository.lastPersonalizedFilter?.cuisineTypes, ['KR']);
    expect(repository.lastPersonalizedFilter?.categories, ['SOUP']);
    controller.dispose();
  });

  test('계정 종료 후 게스트 상태에서는 개인화 API와 선택 이벤트를 사용하지 않음', () async {
    final repository = _PersonalizedFoodRepository();
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );

    await controller.load(isLoggedIn: false);
    await controller.recordCurrentRecommendationSelection();

    expect(controller.historyUsageConsented, isFalse);
    expect(controller.recommendationExposureId, isNull);
    expect(repository.personalizedCallCount, 0);
    expect(repository.commonCallCount, 1);
    expect(repository.selectionCallCount, 0);
    controller.dispose();
  });
}

class _RecoveringFoodRepository extends TestFoodRepository {
  bool failed = false;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    if (!failed) {
      failed = true;
      throw StateError('internal-sensitive-reason');
    }
    return mockFoods;
  }
}

class _PersonalizedFoodRepository extends TestFoodRepository
    implements PersonalizedFoodRecommendationRepository {
  _PersonalizedFoodRepository({this.exposureId = 'exposure-id'});

  final String? exposureId;
  String? selectedExposureId;
  int? selectedPosition;
  int selectionCallCount = 0;
  bool failNextSelection = false;
  final List<String> selectionEventIds = [];
  int personalizedCallCount = 0;
  int commonCallCount = 0;
  RecommendationFilter? lastPersonalizedFilter;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    commonCallCount += 1;
    return mockFoods;
  }

  @override
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    personalizedCallCount += 1;
    lastPersonalizedFilter = filter;
    return FoodRecommendationResult(foods: mockFoods, exposureId: exposureId);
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

class _NoConsentAuthRepository extends MockAuthRepository
    implements HistoryUsageConsentRepository {
  @override
  Future<HistoryUsageConsent> getHistoryUsageConsent() async =>
      const HistoryUsageConsent(
        consented: false,
        currentPolicyVersion: 'privacy-v1',
      );
}
