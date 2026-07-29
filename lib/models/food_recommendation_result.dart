import 'food_item.dart';

/// 추천 음식 목록과 해당 응답의 노출 식별자입니다.
class FoodRecommendationResult {
  const FoodRecommendationResult({required this.foods, this.exposureId});

  final List<FoodItem> foods;
  final String? exposureId;
}
