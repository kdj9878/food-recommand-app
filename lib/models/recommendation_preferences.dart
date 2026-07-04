import 'recommendation_option.dart';

/// 서버에서 받아오는 추천 선호도 옵션입니다.
class RecommendationPreferences {
  /// 음식 나라와 카테고리 옵션을 만듭니다.
  const RecommendationPreferences({
    required this.countries,
    required this.categories,
  });

  /// 추천받을 음식의 나라 옵션 목록입니다.
  final List<RecommendationOption> countries;

  /// 추천받을 음식의 카테고리 옵션 목록입니다.
  final List<RecommendationOption> categories;
}
