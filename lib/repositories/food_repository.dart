import 'dart:async';

import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';

/// 추천 음식 데이터를 제공하는 저장소 인터페이스입니다.
abstract class FoodRepository {
  /// 추천 음식 목록을 반환합니다.
  FutureOr<List<FoodItem>> getRecommendedFoods();

  /// 선택한 음식의 먹방 영상 목록을 반환합니다.
  FutureOr<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  });
}
