import '../data/mock_foods.dart';
import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/recommendation_filter.dart';
import '../models/recommendation_preferences.dart';
import '../models/sort_option.dart';
import 'food_repository.dart';

/// 백엔드 연동 전까지 목 데이터를 반환하는 음식 저장소입니다.
class MockFoodRepository implements FoodRepository {
  /// 목 음식 저장소를 만듭니다.
  const MockFoodRepository();

  @override
  List<FoodItem> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) => mockFoods;

  @override
  FoodItem getFoodDetail(FoodItem food) {
    return mockFoods.firstWhere(
      (item) => item.id == food.id,
      orElse: () => food,
    );
  }

  @override
  RecommendationPreferences getRecommendationPreferences() {
    throw const FoodApiException('추천 음식 설정 옵션은 API 연동에서만 제공됩니다.');
  }

  @override
  List<FoodItem> getLikedFoods() => mockFoods.take(5).toList();

  @override
  void addLikedFood(FoodItem food) {}

  @override
  void removeLikedFood(FoodItem food) {}

  @override
  List<MukbangVideo> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) {
    final videos = food.videos.toList();
    switch (sortOption) {
      case SortOption.latest:
        break;
      case SortOption.likes:
        videos.sort(
          (a, b) => _compactCount(b.likes).compareTo(_compactCount(a.likes)),
        );
      case SortOption.views:
        videos.sort(
          (a, b) => _compactCount(b.views).compareTo(_compactCount(a.views)),
        );
    }

    final start = page * size;
    if (start >= videos.length) {
      return const [];
    }

    final end = start + size;
    return videos.sublist(start, end > videos.length ? videos.length : end);
  }

  int _compactCount(String value) {
    final normalized = value.replaceAll(',', '').trim();
    if (normalized.endsWith('만')) {
      final number = double.tryParse(normalized.replaceAll('만', '')) ?? 0;
      return (number * 10000).round();
    }
    if (normalized.endsWith('천')) {
      final number = double.tryParse(normalized.replaceAll('천', '')) ?? 0;
      return (number * 1000).round();
    }
    return int.tryParse(normalized) ?? 0;
  }
}
