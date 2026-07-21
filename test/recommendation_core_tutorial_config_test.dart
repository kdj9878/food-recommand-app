import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/recommendation_core_tutorial_config.dart';
import 'package:recommend_food_app/controllers/recommendation_core_tutorial_controller.dart';

void main() {
  test('defines an immutable config for every tutorial step', () {
    expect(
      recommendationCoreTutorialConfigs.keys,
      containsAll(RecommendationCoreTutorialStep.values),
    );
  });

  test('uses the correct spotlight target for each main screen step', () {
    expect(
      recommendationCoreTutorialConfigs[RecommendationCoreTutorialStep.swipe]
          ?.spotlightTarget,
      RecommendationCoreTutorialTarget.recommendationCard,
    );
    expect(
      recommendationCoreTutorialConfigs[RecommendationCoreTutorialStep.cardTap]
          ?.spotlightTarget,
      RecommendationCoreTutorialTarget.recommendationCard,
    );
    expect(
      recommendationCoreTutorialConfigs[RecommendationCoreTutorialStep.search]
          ?.spotlightTarget,
      RecommendationCoreTutorialTarget.searchButton,
    );
  });
}
