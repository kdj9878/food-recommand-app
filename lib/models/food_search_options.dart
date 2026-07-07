import 'recommendation_option.dart';

/// 음식 검색 화면에서 사용하는 필터 옵션입니다.
class FoodSearchOptions {
  /// 요리 유형, 카테고리, 태그 옵션을 만듭니다.
  const FoodSearchOptions({
    required this.cuisineTypes,
    required this.categories,
    required this.tags,
  });

  /// 음식 요리 유형 옵션 목록입니다.
  final List<RecommendationOption> cuisineTypes;

  /// 음식 카테고리 옵션 목록입니다.
  final List<RecommendationOption> categories;

  /// 음식 태그 옵션 목록입니다.
  final List<RecommendationOption> tags;
}
