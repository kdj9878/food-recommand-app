/// 추천 음식 조회에 적용할 선택 조건.
class RecommendationFilter {
  /// 음식 요리 유형과 카테고리 조건을 생성
  const RecommendationFilter({
    this.cuisineTypes = const [],
    this.categories = const [],
  });

  /// 추천받을 음식의 요리 유형 조건.
  final List<String> cuisineTypes;

  /// 추천받을 음식의 카테고리 조건.
  final List<String> categories;

  /// 적용할 조건이 하나라도 있는지 여부.
  bool get hasConditions => cuisineTypes.isNotEmpty || categories.isNotEmpty;
}
