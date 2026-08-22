import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/food_detail_controller.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';

import 'helpers/test_food_repository.dart';

void main() {
  test('좋아요 저장 실패 시 이전 상태로 복원', () async {
    final controller = FoodDetailController(
      foodRepository: _FailingLikeFoodRepository(),
      food: mockFoods.first,
    );

    expect(controller.isLiked, isFalse);
    await expectLater(controller.toggleLike(), throwsException);
    expect(controller.isLiked, isFalse);
    expect(controller.isUpdatingLike, isFalse);

    controller.dispose();
  });
}

class _FailingLikeFoodRepository extends TestFoodRepository {
  @override
  Future<void> addLikedFood(FoodItem food) {
    throw Exception('좋아요 저장 실패');
  }
}
