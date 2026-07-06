/// 음식 검색에 적용할 필터입니다.
class FoodSearchFilter {
  /// 음식 이름, 나라, 카테고리, 태그 조건을 가진 검색 필터를 만듭니다.
  const FoodSearchFilter({
    this.query = '',
    this.countryCode,
    this.categoryCode,
    this.tagCodes = const [],
  });

  /// 음식 이름 검색어입니다.
  final String query;

  /// 선택한 나라 코드입니다.
  final String? countryCode;

  /// 선택한 카테고리 코드입니다.
  final String? categoryCode;

  /// 선택한 태그 코드 목록입니다.
  final List<String> tagCodes;
}
