import '../models/food_recommendation_result.dart';
import '../models/recommendation_filter.dart';

/// 인증 회원의 개인화 추천을 조회하는 저장소입니다.
abstract interface class PersonalizedFoodRecommendationRepository {
  /// 회원 선호 조건에 따른 개인화 추천과 노출 ID를 조회
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  });

  /// 추천 노출에서 선택한 음식과 위치를 저장
  Future<void> recordRecommendationSelection({
    required String exposureId,
    required String eventId,
    required String foodId,
    required int position,
  });
}
