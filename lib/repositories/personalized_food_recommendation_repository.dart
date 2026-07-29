import '../models/food_recommendation_result.dart';
import '../models/recommendation_filter.dart';

/// 인증 회원의 개인화 추천을 조회하는 저장소입니다.
abstract interface class PersonalizedFoodRecommendationRepository {
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  });

  Future<void> recordRecommendationSelection({
    required String exposureId,
    required String eventId,
    required String foodId,
    required int position,
  });
}
