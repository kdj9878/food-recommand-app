import 'food_item.dart';

/// 추천 음식 목록과 해당 응답의 노출 식별자입니다.
class FoodRecommendationResult {
  const FoodRecommendationResult({required this.foods, this.exposureId});

  /// 추천된 음식 목록
  final List<FoodItem> foods;

  /// 선택 이벤트를 추천 응답과 연결하는 노출 ID
  final String? exposureId;
}
