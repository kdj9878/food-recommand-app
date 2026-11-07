/// 추천 음식 조회에 적용할 선택 조건.
class RecommendationFilter {
  /// 음식 요리 유형과 카테고리 조건을 생성
  const RecommendationFilter({
    this.cuisineTypes = const [],
    this.categories = const [],
    this.excludedFoodIds = const [],
  });

  /// 추천받을 음식의 요리 유형 조건.
  final List<String> cuisineTypes;

  /// 추천받을 음식의 카테고리 조건.
  final List<String> categories;

  /// 최근 추천 목록에 포함되어 이번 조회에서 제외할 음식 식별자
  final List<String> excludedFoodIds;

  /// 적용할 조건이 하나라도 있는지 여부.
  bool get hasConditions => cuisineTypes.isNotEmpty || categories.isNotEmpty;
}
