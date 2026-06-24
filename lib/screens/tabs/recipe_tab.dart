import 'package:flutter/material.dart';

import '../../models/food_item.dart';
import '../../widgets/recipe_step_tile.dart';

/// 음식의 조리 단계를 목록으로 보여주는 탭 콘텐츠입니다.
class RecipeTab extends StatelessWidget {
  /// [food]의 레시피 탭을 만듭니다.
  const RecipeTab({required this.food, super.key});

  /// 레시피 단계를 표시할 음식 정보입니다.
  final FoodItem food;

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.only(top: 4, bottom: 28),
      children: [
        Text(
          '${food.name} 조리 과정',
          style: const TextStyle(
            fontSize: 26,
            height: 1.12,
            fontWeight: FontWeight.w900,
          ),
        ),
        const SizedBox(height: 14),
        for (var index = 0; index < food.recipeSteps.length; index++)
          RecipeStepTile(
            number: index + 1,
            text: food.recipeSteps[index],
          ),
      ],
    );
  }
}
