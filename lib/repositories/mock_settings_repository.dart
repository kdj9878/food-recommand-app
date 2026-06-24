import '../models/recommendation_preferences.dart';
import 'settings_repository.dart';

/// 백엔드 연동 전까지 목 설정 옵션을 반환하는 저장소입니다.
class MockSettingsRepository implements SettingsRepository {
  /// 목 설정 저장소를 만듭니다.
  const MockSettingsRepository();

  @override
  RecommendationPreferences getRecommendationPreferences() {
    return const RecommendationPreferences(
      countries: ['한식', '일식', '중식', '양식', '동남아식', '멕시칸', '인도식'],
      categories: ['국물', '면/전골', '패스트푸드', '밥/덮밥', '구이/볶음', '샐러드/가벼운 음식'],
    );
  }
}
