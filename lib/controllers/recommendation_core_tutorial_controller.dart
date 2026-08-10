/// 핵심 추천 기능 튜토리얼의 현재 단계
enum RecommendationCoreTutorialStep {
  /// 추천 카드를 좌우로 넘기는 단계
  swipe,

  /// 추천 카드를 선택하는 단계
  cardTap,

  /// 음식 상세 탭을 확인하는 단계
  detailTab,

  /// 음식 검색 화면을 여는 단계
  search,
}

/// 튜토리얼 진행을 발생시키는 사용자 행동
enum RecommendationCoreTutorialEvent {
  /// 현재 안내를 건너뜀
  skip,

  /// 추천 카드를 좌우로 넘김
  cardSwiped,

  /// 추천 카드를 선택함
  cardTapped,

  /// 음식 상세 탭 안내를 완료함
  detailTabCompleted,

  /// 검색 화면에서 추천 화면으로 돌아옴
  searchReturned,
}

/// 단계 전환과 함께 화면이 실행할 부가 동작
enum RecommendationCoreTutorialEffect {
  /// 부가 동작 없음
  none,

  /// 음식 상세 화면 열기
  openDetail,

  /// 회원 전용 기능 안내 표시
  showMemberFeatures,
}

/// 사용자 행동에 따라 핵심 추천 기능 튜토리얼 단계를 전환
class RecommendationCoreTutorialController {
  /// [isEnabled]가 `true`이면 첫 단계에서 시작하는 튜토리얼 생성
  RecommendationCoreTutorialController({required bool isEnabled})
    : _step = isEnabled ? RecommendationCoreTutorialStep.swipe : null;

  RecommendationCoreTutorialStep? _step;

  /// 현재 단계이며 튜토리얼 종료 후에는 `null`
  RecommendationCoreTutorialStep? get step => _step;

  /// 사용자 행동을 반영하고 화면이 실행할 부가 동작을 반환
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
