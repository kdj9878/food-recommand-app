/// 회원이 선택한 추천 음식 조건입니다.
class MemberRecommendationPreferences {
  /// 회원 추천 음식 조건을 만듭니다.
  const MemberRecommendationPreferences({
    required this.countryCodes,
    required this.categoryCodes,
  });

  /// 회원이 선택한 음식 나라 코드 목록입니다.
  final List<String> countryCodes;

  /// 회원이 선택한 음식 카테고리 코드 목록입니다.
  final List<String> categoryCodes;
}
