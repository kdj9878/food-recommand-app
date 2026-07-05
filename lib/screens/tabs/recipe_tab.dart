import 'package:flutter/material.dart';

import '../../models/ai_recipe.dart';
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
    final recipe = food.aiRecipe;
    if (recipe == null) {
      return const Center(
        child: Text(
          '레시피를 준비 중입니다.',
          style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
        ),
      );
    }

    return ListView(
      padding: const EdgeInsets.only(top: 4, bottom: 28),
      children: [
        Text(
          '${food.name} AI 간단 레시피',
          style: const TextStyle(
            fontSize: 26,
            height: 1.12,
            fontWeight: FontWeight.w900,
          ),
        ),
        const SizedBox(height: 14),
        Text(
          recipe.summary,
          style: TextStyle(
            color: Colors.grey.shade800,
            fontSize: 15,
            height: 1.45,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 18),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            _RecipeMetaChip(label: recipe.serving),
            _RecipeMetaChip(label: '${recipe.cookingTimeMinutes}분'),
            _RecipeMetaChip(label: _difficultyLabel(recipe.difficulty)),
          ],
        ),
        const SizedBox(height: 24),
        const _SectionTitle('필요한 재료'),
        const SizedBox(height: 10),
        for (final ingredient in recipe.ingredients)
          _IngredientRow(ingredient: ingredient),
        const SizedBox(height: 24),
        const _SectionTitle('간단한 레시피'),
        const SizedBox(height: 10),
        for (var index = 0; index < recipe.steps.length; index++)
          RecipeStepTile(number: index + 1, text: recipe.steps[index]),
      ],
    );
  }

  String _difficultyLabel(String difficulty) {
    return switch (difficulty) {
      'EASY' => '쉬움',
      'NORMAL' => '보통',
      'HARD' => '어려움',
      _ => difficulty,
    };
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Text(
      text,
      style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w900),
    );
  }
}

class _RecipeMetaChip extends StatelessWidget {
  const _RecipeMetaChip({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: const Color(0xFFF4F0EA),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Text(
          label,
          style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w800),
        ),
      ),
    );
  }
}

class _IngredientRow extends StatelessWidget {
  const _IngredientRow({required this.ingredient});

  final AiRecipeIngredient ingredient;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        children: [
          Expanded(
            child: Text(
              ingredient.name,
              style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
            ),
          ),
          const SizedBox(width: 12),
          Text(
            ingredient.amount,
            style: TextStyle(
              color: Colors.grey.shade700,
              fontSize: 14,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
