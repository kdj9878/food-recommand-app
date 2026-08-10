/// AI 레시피에 포함된 단일 재료와 사용량
class AiRecipeIngredient {
  /// [name]과 [amount]로 단일 레시피 재료 생성
  const AiRecipeIngredient({required this.name, required this.amount});

  /// 재료 이름
  final String name;

  /// 레시피에 필요한 재료 분량
  final String amount;
}

/// 음식 상세 화면에 표시할 AI 생성 레시피
class AiRecipe {
  /// 요약, 조리 정보, 재료와 단계로 AI 레시피 생성
  const AiRecipe({
    required this.summary,
    required this.serving,
    required this.cookingTimeMinutes,
    required this.difficulty,
    required this.sourceType,
    required this.ingredients,
    required this.steps,
  });

  /// 레시피 요약
  final String summary;

  /// 조리 분량
  final String serving;

  /// 예상 조리 시간
  final int cookingTimeMinutes;

  /// 조리 난이도
  final String difficulty;

  /// 레시피 생성 또는 출처 유형
  final String sourceType;

  /// 조리에 필요한 재료 목록
  final List<AiRecipeIngredient> ingredients;

  /// 순서대로 수행할 조리 단계
  final List<String> steps;
}
