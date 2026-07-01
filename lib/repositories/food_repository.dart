import 'dart:async';

import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';

/// 추천 음식 데이터를 제공하는 저장소 인터페이스입니다.
abstract class FoodRepository {
  /// 추천 음식 목록을 반환합니다.
  FutureOr<List<FoodItem>> getRecommendedFoods();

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
