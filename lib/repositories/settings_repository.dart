import '../models/recommendation_preferences.dart';

/// 설정 화면에 필요한 서버 제공 옵션을 가져오는 저장소 인터페이스입니다.
abstract class SettingsRepository {
  /// 추천 선호도 옵션을 반환합니다.
  RecommendationPreferences getRecommendationPreferences();
}
