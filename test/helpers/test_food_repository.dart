import 'dart:async';

import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/models/recommendation_preferences.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/mock_food_repository.dart';

/// 테스트별 동작만 재정의할 수 있도록 기본 목 저장소에 위임합니다.
class TestFoodRepository implements FoodRepository {
  const TestFoodRepository();

  static const _delegate = MockFoodRepository();

  @override
  FutureOr<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) => _delegate.getRecommendedFoods(filter: filter);

  @override
  FutureOr<FoodItem> getFoodDetail(FoodItem food) =>
      _delegate.getFoodDetail(food);

  @override
  FutureOr<List<FoodItem>> searchFoods(FoodSearchFilter filter) =>
      _delegate.searchFoods(filter);

  @override
  FutureOr<FoodSearchOptions> getFoodSearchOptions() =>
      _delegate.getFoodSearchOptions();

  @override
  FutureOr<RecommendationPreferences> getRecommendationPreferences() =>
      _delegate.getRecommendationPreferences();

  @override
  FutureOr<List<FoodItem>> getLikedFoods() => _delegate.getLikedFoods();

  @override
  FutureOr<void> addLikedFood(FoodItem food) {
    _delegate.addLikedFood(food);
  }

  @override
  FutureOr<void> removeLikedFood(FoodItem food) {
    _delegate.removeLikedFood(food);
  }

  @override
  FutureOr<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) => _delegate.getMukbangVideos(
    food,
    sortOption: sortOption,
    page: page,
    size: size,
  );
}
