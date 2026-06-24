import '../models/food_item.dart';

/// 추천 음식 데이터를 제공하는 저장소 인터페이스입니다.
abstract class FoodRepository {
  /// 추천 음식 목록을 반환합니다.
  List<FoodItem> getRecommendedFoods();
}
