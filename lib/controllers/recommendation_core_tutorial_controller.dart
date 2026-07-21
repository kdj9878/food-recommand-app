enum RecommendationCoreTutorialStep { swipe, cardTap, detailTab, search }

enum RecommendationCoreTutorialEvent {
  skip,
  cardSwiped,
  cardTapped,
  detailTabCompleted,
  searchReturned,
}

enum RecommendationCoreTutorialEffect { none, openDetail, showMemberFeatures }

class RecommendationCoreTutorialController {
  RecommendationCoreTutorialController({required bool isEnabled})
    : _step = isEnabled ? RecommendationCoreTutorialStep.swipe : null;

  RecommendationCoreTutorialStep? _step;

  RecommendationCoreTutorialStep? get step => _step;

  RecommendationCoreTutorialEffect advance(
    RecommendationCoreTutorialEvent event,
  ) {
    return switch ((step, event)) {
      (
        RecommendationCoreTutorialStep.swipe,
        RecommendationCoreTutorialEvent.skip ||
            RecommendationCoreTutorialEvent.cardSwiped,
      ) =>
        _moveTo(RecommendationCoreTutorialStep.cardTap),
      (
        RecommendationCoreTutorialStep.cardTap,
        RecommendationCoreTutorialEvent.skip ||
            RecommendationCoreTutorialEvent.cardTapped,
      ) =>
        _moveTo(
          RecommendationCoreTutorialStep.detailTab,
          RecommendationCoreTutorialEffect.openDetail,
        ),
      (
        RecommendationCoreTutorialStep.detailTab,
        RecommendationCoreTutorialEvent.detailTabCompleted,
      ) =>
        _moveTo(RecommendationCoreTutorialStep.search),
      (
        RecommendationCoreTutorialStep.search,
        RecommendationCoreTutorialEvent.skip ||
            RecommendationCoreTutorialEvent.searchReturned,
      ) =>
        _moveTo(null, RecommendationCoreTutorialEffect.showMemberFeatures),
      _ => RecommendationCoreTutorialEffect.none,
    };
  }

  RecommendationCoreTutorialEffect _moveTo(
    RecommendationCoreTutorialStep? nextStep, [
    RecommendationCoreTutorialEffect effect =
        RecommendationCoreTutorialEffect.none,
  ]) {
    _step = nextStep;
    return effect;
  }
}
