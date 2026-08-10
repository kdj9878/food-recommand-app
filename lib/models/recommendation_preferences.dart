import 'recommendation_option.dart';

/// 서버에서 받아오는 추천 선호도 옵션.
class RecommendationPreferences {
  /// 음식 요리 유형과 카테고리 옵션을 생성
  const RecommendationPreferences({
    required this.cuisineTypes,
    required this.categories,
  });

  /// 추천받을 음식의 요리 유형 옵션 목록.
  final List<RecommendationOption> cuisineTypes;

  /// 추천받을 음식의 카테고리 옵션 목록.
  final List<RecommendationOption> categories;
}
