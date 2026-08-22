import 'dart:async';

import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';

import 'test_food_repository.dart';

class DeferredSearchFoodRepository extends TestFoodRepository {
  final Map<String, Completer<List<FoodItem>>> _searches = {};

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) {
    return (_searches[filter.query] ??= Completer<List<FoodItem>>()).future;
  }

  void completeSearch(String query, List<FoodItem> foods) {
    _searches[query]!.complete(foods);
  }

  void failSearch(String query, String message) {
    _searches[query]!.completeError(FoodApiException(message));
  }
}

class DeferredMukbangFoodRepository extends TestFoodRepository {
  final Map<SortOption, Completer<List<MukbangVideo>>> _requests = {};

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) {
    return (_requests[sortOption] ??= Completer<List<MukbangVideo>>()).future;
  }

  void complete(SortOption sortOption, List<MukbangVideo> videos) {
    _requests[sortOption]!.complete(videos);
  }
}
