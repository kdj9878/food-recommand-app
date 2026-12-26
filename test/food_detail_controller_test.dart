import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/food_detail_controller.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';

import 'helpers/test_food_repository.dart';

void main() {
  for (final failOldRequest in [false, true]) {
    test(
      '언어 무효화 뒤 이전 상세 ${failOldRequest ? '실패' : '성공'}는 새 상세를 변경하지 않음',
      () async {
        final repository = _DelayedDetailRepository();
        final controller = FoodDetailController(
          foodRepository: repository,
          food: mockFoods.first,
        );
        addTearDown(controller.dispose);
        final previous = controller.loadFoodDetail();
        controller.invalidateLanguage();
        await controller.loadFoodDetail();
        expect(controller.food, same(mockFoods.last));
        if (failOldRequest) {
          repository.pending.completeError(StateError('old request'));
        } else {
          repository.pending.complete(mockFoods.first);
        }
        await previous;
        expect(controller.food, same(mockFoods.last));
        expect(controller.isLoadingDetail, isFalse);
      },
    );
  }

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

class _DelayedDetailRepository extends TestFoodRepository {
  final pending = Completer<FoodItem>();
  var calls = 0;

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) =>
      calls++ == 0 ? pending.future : Future.value(mockFoods.last);
}

class _FailingLikeFoodRepository extends TestFoodRepository {
  @override
  Future<void> addLikedFood(FoodItem food) {
    throw Exception('좋아요 저장 실패');
  }
}
