/// 추천 음식 조회에 적용할 선택 조건입니다.
class RecommendationFilter {
  /// 음식 나라와 카테고리 조건을 만듭니다.
  const RecommendationFilter({
    this.countries = const [],
    this.categories = const [],
  });

  /// 추천받을 음식의 나라 조건입니다.
  final List<String> countries;

  /// 추천받을 음식의 카테고리 조건입니다.
  final List<String> categories;

  /// 적용할 조건이 하나라도 있는지 여부입니다.
  bool get hasConditions => countries.isNotEmpty || categories.isNotEmpty;
}
