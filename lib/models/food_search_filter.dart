/// 음식 검색에 적용할 필터입니다.
class FoodSearchFilter {
  /// 음식 이름, 요리 유형, 카테고리, 태그 조건을 가진 검색 필터를 만듭니다.
  const FoodSearchFilter({
    this.query = '',
    this.cuisineTypeCodes = const [],
    this.categoryCodes = const [],
    this.tagCodes = const [],
  });

  /// 음식 이름 검색어입니다.
  final String query;

  /// 선택한 요리 유형 코드 목록입니다.
  final List<String> cuisineTypeCodes;

  /// 선택한 카테고리 코드 목록입니다.
  final List<String> categoryCodes;

  /// 선택한 태그 코드 목록입니다.
  final List<String> tagCodes;
}
