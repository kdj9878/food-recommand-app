class AiRecipeIngredient {
  const AiRecipeIngredient({required this.name, required this.amount});

  final String name;
  final String amount;
}

class AiRecipe {
  const AiRecipe({
    required this.summary,
    required this.serving,
    required this.cookingTimeMinutes,
    required this.difficulty,
    required this.sourceType,
    required this.ingredients,
    required this.steps,
  });

  final String summary;
  final String serving;
  final int cookingTimeMinutes;
  final String difficulty;
  final String sourceType;
  final List<AiRecipeIngredient> ingredients;
  final List<String> steps;
}
