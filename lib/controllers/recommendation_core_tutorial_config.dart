import '../l10n/l10n.dart';

import 'recommendation_core_tutorial_controller.dart';

/// 튜토리얼 오버레이가 강조할 화면 요소
enum RecommendationCoreTutorialTarget {
  /// 현재 추천 음식 카드
  recommendationCard,

  /// 상단 음식 검색 버튼
  searchButton,
}

/// 튜토리얼 단계별 문구와 강조 영역 설정
class RecommendationCoreTutorialConfig {
  /// 안내 문구와 강조 대상 및 여백으로 튜토리얼 화면 설정 생성
  const RecommendationCoreTutorialConfig({
    required this.message,
    required this.spotlightTarget,
    required this.spotlightPadding,
    this.instruction,
  });

  /// 강조 영역에 표시할 기본 안내 문구
  final String message;

  /// 사용자가 수행할 행동을 보충하는 문구
  final String? instruction;

  /// 오버레이가 강조할 화면 요소
  final RecommendationCoreTutorialTarget spotlightTarget;

  /// 강조 영역 바깥에 추가할 여백
  final double spotlightPadding;
}

/// 핵심 추천 기능 튜토리얼 단계별 화면 설정
Map<RecommendationCoreTutorialStep, RecommendationCoreTutorialConfig>
get recommendationCoreTutorialConfigs =>
    <RecommendationCoreTutorialStep, RecommendationCoreTutorialConfig>{
      RecommendationCoreTutorialStep.swipe: RecommendationCoreTutorialConfig(
        message: appL10n.swipeTutorial,
        instruction: appL10n.swipeTutorialInstruction,
        spotlightTarget: RecommendationCoreTutorialTarget.recommendationCard,
        spotlightPadding: 0,
      ),
      RecommendationCoreTutorialStep.cardTap: RecommendationCoreTutorialConfig(
        message: appL10n.cardTapTutorial,
        instruction: appL10n.cardTapTutorialInstruction,
        spotlightTarget: RecommendationCoreTutorialTarget.recommendationCard,
        spotlightPadding: 0,
      ),
      RecommendationCoreTutorialStep
          .detailTab: RecommendationCoreTutorialConfig(
        message: '',
        spotlightTarget: RecommendationCoreTutorialTarget.recommendationCard,
        spotlightPadding: 4,
      ),
      RecommendationCoreTutorialStep.search: RecommendationCoreTutorialConfig(
        message: appL10n.searchTutorial,
        instruction: appL10n.searchTutorialInstruction,
        spotlightTarget: RecommendationCoreTutorialTarget.searchButton,
        spotlightPadding: 4,
      ),
    };
