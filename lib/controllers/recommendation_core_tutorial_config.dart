import 'recommendation_core_tutorial_controller.dart';

enum RecommendationCoreTutorialTarget { recommendationCard, searchButton }

class RecommendationCoreTutorialConfig {
  const RecommendationCoreTutorialConfig({
    required this.message,
    required this.spotlightTarget,
    required this.spotlightPadding,
    this.instruction,
  });

  final String message;
  final String? instruction;
  final RecommendationCoreTutorialTarget spotlightTarget;
  final double spotlightPadding;
}

const recommendationCoreTutorialConfigs =
    <RecommendationCoreTutorialStep, RecommendationCoreTutorialConfig>{
      RecommendationCoreTutorialStep.swipe: RecommendationCoreTutorialConfig(
        message: '카드를 좌우로 밀어보세요',
        instruction: '실제로 스와이프하면 다음 안내로 넘어갑니다.',
        spotlightTarget: RecommendationCoreTutorialTarget.recommendationCard,
        spotlightPadding: 0,
      ),
      RecommendationCoreTutorialStep.cardTap: RecommendationCoreTutorialConfig(
        message: '추천 카드를 눌러보세요',
        instruction: '음식 정보와 레시피를 확인할 수 있어요.',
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
        message: '검색 버튼을 눌러 원하는 음식을 찾아보세요',
        instruction: '오른쪽 위 검색 아이콘을 눌러주세요.',
        spotlightTarget: RecommendationCoreTutorialTarget.searchButton,
        spotlightPadding: 4,
      ),
    };
