import '../data/mock_foods.dart';
import '../models/food_item.dart';
import 'food_repository.dart';

/// 백엔드 연동 전까지 목 데이터를 반환하는 음식 저장소입니다.
class MockFoodRepository implements FoodRepository {
  /// 목 음식 저장소를 만듭니다.
  const MockFoodRepository();

  @override
  List<FoodItem> getRecommendedFoods() => mockFoods;
}
