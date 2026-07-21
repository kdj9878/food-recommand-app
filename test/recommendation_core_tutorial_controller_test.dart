import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/controllers/recommendation_core_tutorial_controller.dart';

void main() {
  test('advances through the core tutorial events', () {
    final controller = RecommendationCoreTutorialController(isEnabled: true);

    expect(controller.step, RecommendationCoreTutorialStep.swipe);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.cardSwiped),
      RecommendationCoreTutorialEffect.none,
    );
    expect(controller.step, RecommendationCoreTutorialStep.cardTap);

    expect(
      controller.advance(RecommendationCoreTutorialEvent.cardTapped),
      RecommendationCoreTutorialEffect.openDetail,
    );
    expect(controller.step, RecommendationCoreTutorialStep.detailTab);

    controller.advance(RecommendationCoreTutorialEvent.detailTabCompleted);
    expect(controller.step, RecommendationCoreTutorialStep.search);

    expect(
      controller.advance(RecommendationCoreTutorialEvent.searchReturned),
      RecommendationCoreTutorialEffect.showMemberFeatures,
    );
    expect(controller.step, isNull);
  });

  test('skip uses the same transition rules', () {
    final controller = RecommendationCoreTutorialController(isEnabled: true);

    controller.advance(RecommendationCoreTutorialEvent.skip);
    expect(controller.step, RecommendationCoreTutorialStep.cardTap);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.skip),
      RecommendationCoreTutorialEffect.openDetail,
    );
  });

  test('disabled tutorial ignores events', () {
    final controller = RecommendationCoreTutorialController(isEnabled: false);

    expect(controller.step, isNull);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.skip),
      RecommendationCoreTutorialEffect.none,
    );
  });

  test('ignores events that do not match the current step', () {
    final controller = RecommendationCoreTutorialController(isEnabled: true);

    expect(
      controller.advance(RecommendationCoreTutorialEvent.cardTapped),
      RecommendationCoreTutorialEffect.none,
    );
    expect(controller.step, RecommendationCoreTutorialStep.swipe);

    controller.advance(RecommendationCoreTutorialEvent.cardSwiped);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.searchReturned),
      RecommendationCoreTutorialEffect.none,
    );
    expect(controller.step, RecommendationCoreTutorialStep.cardTap);

    controller.advance(RecommendationCoreTutorialEvent.cardTapped);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.skip),
      RecommendationCoreTutorialEffect.none,
    );
    expect(controller.step, RecommendationCoreTutorialStep.detailTab);

    controller.advance(RecommendationCoreTutorialEvent.detailTabCompleted);
    controller.advance(RecommendationCoreTutorialEvent.searchReturned);
    expect(
      controller.advance(RecommendationCoreTutorialEvent.cardSwiped),
      RecommendationCoreTutorialEffect.none,
    );
    expect(controller.step, isNull);
  });
}
