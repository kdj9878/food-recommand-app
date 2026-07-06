import 'dart:async';

import '../models/food_item.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/mukbang_video.dart';
import '../models/recommendation_filter.dart';
import '../models/recommendation_preferences.dart';
import '../models/sort_option.dart';

/// 추천 음식 데이터를 제공하는 저장소 인터페이스입니다.
abstract class FoodRepository {
  /// 추천 음식 목록을 반환합니다.
  FutureOr<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  });

  /// 선택한 음식의 상세 정보를 반환합니다.
  FutureOr<FoodItem> getFoodDetail(FoodItem food);

  /// 전체 음식 목록에서 검색어와 일치하는 음식을 반환합니다.
  FutureOr<List<FoodItem>> searchFoods(FoodSearchFilter filter);

  /// 음식 검색 필터 옵션 목록을 반환합니다.
  FutureOr<FoodSearchOptions> getFoodSearchOptions();

  /// 추천 음식 조건 옵션 목록을 반환합니다.
  FutureOr<RecommendationPreferences> getRecommendationPreferences();

  /// 사용자가 좋아요 한 음식 목록을 반환합니다.
  FutureOr<List<FoodItem>> getLikedFoods();

  /// 선택한 음식을 좋아요 목록에 추가합니다.
  FutureOr<void> addLikedFood(FoodItem food);

  /// 선택한 음식을 좋아요 목록에서 제거합니다.
  FutureOr<void> removeLikedFood(FoodItem food);

  /// 선택한 음식의 먹방 영상 목록을 반환합니다.
  FutureOr<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  });
}

/// 추천 음식 API 호출 실패를 나타냅니다.
class FoodApiException implements Exception {
  /// 예외 메시지를 가진 API 예외를 만듭니다.
  const FoodApiException(this.message);

  /// 사용자에게 표시할 메시지입니다.
  final String message;

  @override
  String toString() => message;
}
