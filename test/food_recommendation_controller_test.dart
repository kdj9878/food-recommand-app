import 'dart:async';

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
  test('언어 무효화는 표현을 비우고 최근 음식 ID를 유지하며 이전 응답 무시', () async {
    final repository = _RotatingFoodRepository(5);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    await controller.load(isLoggedIn: false);
    final delayed = Completer<List<FoodItem>>();
    repository.delayed = delayed;
    final previous = controller.load(isLoggedIn: false);
    controller.invalidateLanguage();
    expect(controller.foods, isEmpty);
    await controller.load(isLoggedIn: false);
    expect(repository.filters.last.excludedFoodIds, ['1']);
    delayed.complete([repository.candidates.last]);
    await previous;
    expect(controller.currentFood.id, '2');
  });

  test('최근 3개 목록은 제외하고 네 번째 초기화에서 다시 허용', () async {
    final repository = _RotatingFoodRepository(5);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    for (final expectedId in ['1', '2', '3', '4', '1']) {
      await controller.load(isLoggedIn: false);
      expect(controller.currentFood.id, expectedId);
    }
    expect(repository.filters.last.excludedFoodIds, ['2', '3', '4']);
  });

  test('후보가 소진되면 가장 오래된 목록부터 제외 해제', () async {
    final repository = _RotatingFoodRepository(2);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    await controller.load(isLoggedIn: false);
    await controller.load(isLoggedIn: false);
    await controller.load(isLoggedIn: false);
    expect(controller.currentFood.id, '1');
    expect(repository.filters[2].excludedFoodIds, ['1', '2']);
    expect(repository.filters[3].excludedFoodIds, ['2']);
  });

  test('실패한 초기화는 최근 목록을 만료시키지 않고 재시도 시 같은 제외 조건 사용', () async {
    final repository = _RotatingFoodRepository(5);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    await controller.load(isLoggedIn: false);
    repository.failNext = true;
    await controller.load(isLoggedIn: false);
    expect(controller.currentFood.id, '1');
    await controller.load(isLoggedIn: false);
    expect(repository.filters[1].excludedFoodIds, ['1']);
    expect(repository.filters[2].excludedFoodIds, ['1']);
    expect(controller.currentFood.id, '2');
  });

  test('늦게 도착한 빈 응답은 제외 해제 재요청이나 이력 변경 없이 무시', () async {
    final repository = _RotatingFoodRepository(5);
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    await controller.load(isLoggedIn: false);
    final delayed = Completer<List<FoodItem>>();
    repository.delayed = delayed;
    final previous = controller.load(isLoggedIn: false);
    await controller.load(isLoggedIn: false);
    delayed.complete([]);
    await previous;
    expect(repository.filters, hasLength(3));
    expect(controller.currentFood.id, '2');
    await controller.load(isLoggedIn: false);
    expect(repository.filters.last.excludedFoodIds, ['1', '2']);
  });

  test('회원 개인화 요청에도 최근 목록 제외 조건 전달', () async {
    final repository = _PersonalizedFoodRepository();
    final controller = FoodRecommendationController(
      foodRepository: repository,
      authRepository: const MockAuthRepository(),
    );
    addTearDown(controller.dispose);
    await controller.load(isLoggedIn: true);
    final ids = controller.foods.map((food) => food.id).toList();
    await controller.load(isLoggedIn: true);
    expect(repository.lastPersonalizedFilter?.excludedFoodIds, ids);
  });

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

class _RotatingFoodRepository extends TestFoodRepository {
  _RotatingFoodRepository(int count)
    : candidates = List.generate(
        count,
        (index) => FoodItem(
          id: '${index + 1}',
          name: '음식 $index',
          cuisineType: 'KR',
          shortDescription: '',
          description: '',
          imageUrl: '',
          tags: [],
          videos: [],
        ),
      );

  final List<FoodItem> candidates;
  final List<RecommendationFilter> filters = [];
  bool failNext = false;
  Completer<List<FoodItem>>? delayed;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    filters.add(filter);
    if (failNext) {
      failNext = false;
      throw StateError('test failure');
    }
    final pending = delayed;
    if (pending != null) {
      delayed = null;
      return pending.future;
    }
    return candidates
        .where((food) => !filter.excludedFoodIds.contains(food.id))
        .take(1)
        .toList();
  }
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
