import '../data/mock_foods.dart';
import '../models/food_item.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/mukbang_video.dart';
import '../models/recommendation_filter.dart';
import '../models/recommendation_option.dart';
import '../models/recommendation_preferences.dart';
import '../models/sort_option.dart';
import 'food_repository.dart';

/// 백엔드 연동 전까지 목 데이터를 반환하는 음식 저장소.
class MockFoodRepository implements FoodRepository {
  /// 목 음식 저장소를 생성
  const MockFoodRepository();

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async => mockFoods
      .where((food) => !filter.excludedFoodIds.contains(food.id))
      .toList();

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    return mockFoods.firstWhere(
      (item) => item.id == food.id,
      orElse: () => food,
    );
  }

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
    final keyword = filter.query.trim().toLowerCase();
    return mockFoods
        .where(
          (food) =>
              keyword.isEmpty || food.name.toLowerCase().contains(keyword),
        )
        .where(
          (food) =>
              filter.cuisineTypeCodes.isEmpty ||
              filter.cuisineTypeCodes.any(
                (code) => food.cuisineType == _optionName(code),
              ),
        )
        .where(
          (food) =>
              filter.categoryCodes.isEmpty ||
              filter.categoryCodes.any(
                (code) =>
                    _withSearchCategory(food).category == _optionName(code),
              ),
        )
        .where(
          (food) => filter.tagCodes.every(
            (code) => food.tags.contains(_optionName(code)),
          ),
        )
        .map(_withSearchCategory)
        .toList();
  }

  @override
  Future<int> countFoods(FoodSearchFilter filter) async =>
      (await searchFoods(filter)).length;

  String _optionName(String code) {
    const names = {'KR': '한국', 'CN': '중국', 'SOUP': '국물', 'SPICY': '매운맛'};
    return names[code] ?? code;
  }

  @override
  Future<FoodSearchOptions> getFoodSearchOptions() async {
    return const FoodSearchOptions(
      cuisineTypes: [
        RecommendationOption(code: 'KR', name: '한국'),
        RecommendationOption(code: 'CN', name: '중국'),
      ],
      categories: [RecommendationOption(code: 'SOUP', name: '국물')],
      tags: [RecommendationOption(code: 'SPICY', name: '매운맛')],
    );
  }

  FoodItem _withSearchCategory(FoodItem food) {
    return FoodItem(
      id: food.id,
      name: food.name,
      cuisineType: food.cuisineType,
      category: food.tags.contains('국물') ? '국물' : '',
      shortDescription: food.shortDescription,
      description: food.description,
      imageUrl: food.imageUrl,
      tags: food.tags,
      videos: food.videos,
      aiRecipe: food.aiRecipe,
    );
  }

  @override
  Future<RecommendationPreferences> getRecommendationPreferences() async {
    throw const FoodApiException('추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
  }

  @override
  Future<List<FoodItem>> getLikedFoods() async => mockFoods.take(5).toList();

  @override
  Future<void> addLikedFood(FoodItem food) async {}

  @override
  Future<void> removeLikedFood(FoodItem food) async {}

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) async {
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
