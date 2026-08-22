import 'food_item.dart';

/// 추천 음식 목록과 해당 응답의 노출 식별자.
class FoodRecommendationResult {
  /// [foods]와 선택적인 [exposureId]로 추천 응답 생성
  const FoodRecommendationResult({required this.foods, this.exposureId});

  /// 추천된 음식 목록
  final List<FoodItem> foods;

  /// 선택 이벤트를 추천 응답과 연결하는 노출 ID
  final String? exposureId;
}
