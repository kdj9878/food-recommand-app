import 'package:shared_preferences/shared_preferences.dart';

/// 온보딩과 추천 카드 제스처 안내의 노출 상태를 저장.
abstract interface class OnboardingProgressStore {
  /// 현재 버전의 전체 온보딩 표시 필요 여부를 반환
  Future<bool> shouldShowOnboarding();

  /// 현재 버전의 전체 온보딩을 완료 처리
  Future<void> completeOnboarding();

  /// 추천 카드 제스처 안내 표시 필요 여부를 반환
  Future<bool> shouldShowGestureHint();

  /// 추천 카드 제스처 안내를 완료 처리
  Future<void> completeGestureHint();

  /// 좋아요 기능 안내 표시 필요 여부를 반환
  Future<bool> shouldShowLikeTutorial();

  /// 좋아요 기능 안내를 완료 처리
  Future<void> completeLikeTutorial();

  /// 좋아요 음식 버튼 안내가 예약됐는지 반환
  Future<bool> shouldShowLikedFoodsButtonTutorial();

  /// 추천 설정 완료 후 좋아요 음식 버튼 안내를 예약
  Future<void> scheduleLikedFoodsButtonTutorial();

  /// 좋아요 음식 버튼 안내를 완료 처리
  Future<void> completeLikedFoodsButtonTutorial();

  /// 룰렛 기능 안내가 예약됐는지 반환
  Future<bool> shouldShowRouletteTutorial();

  /// 다음 적절한 시점에 룰렛 기능 안내가 표시되도록 예약
  Future<void> scheduleRouletteTutorial();

  /// 예약된 룰렛 기능 안내를 완료 처리
  Future<void> completeRouletteTutorial();
}

/// 기기의 일반 설정 저장소에 온보딩 진행 상태를 보관.
class SharedPreferencesOnboardingProgressStore
    implements OnboardingProgressStore {
  /// 선택적인 [preferences]를 사용하는 온보딩 상태 저장소 생성
  SharedPreferencesOnboardingProgressStore({
    SharedPreferencesAsync? preferences,
  }) : _preferences = preferences ?? SharedPreferencesAsync();

  /// 콘텐츠 변경 시 기존 완료 상태를 무효화하는 온보딩 버전
  static const currentOnboardingVersion = 2;
  static const _onboardingVersionKey = 'completed_onboarding_version';
  static const _gestureHintCompletedKey =
      'completed_recommendation_gesture_hint';
  static const _likeTutorialCompletedKey = 'completed_like_tutorial';
  static const _likedFoodsButtonTutorialPendingKey =
      'pending_liked_foods_button_tutorial';
  static const _rouletteTutorialPendingKey = 'pending_signup_roulette_tutorial';

  final SharedPreferencesAsync _preferences;

  @override
  Future<bool> shouldShowOnboarding() async {
    final completedVersion = await _preferences.getInt(_onboardingVersionKey);
    return completedVersion != currentOnboardingVersion;
  }

  @override
  Future<void> completeOnboarding() {
    return _preferences.setInt(_onboardingVersionKey, currentOnboardingVersion);
  }

  @override
  Future<bool> shouldShowGestureHint() async {
    return !(await _preferences.getBool(_gestureHintCompletedKey) ?? false);
  }

  @override
  Future<void> completeGestureHint() {
    return _preferences.setBool(_gestureHintCompletedKey, true);
  }

  @override
  Future<bool> shouldShowLikeTutorial() async {
    return !(await _preferences.getBool(_likeTutorialCompletedKey) ?? false);
  }

  @override
  Future<void> completeLikeTutorial() {
    return _preferences.setBool(_likeTutorialCompletedKey, true);
  }

  @override
  Future<bool> shouldShowLikedFoodsButtonTutorial() async {
    return await _preferences.getBool(_likedFoodsButtonTutorialPendingKey) ??
        false;
  }

  @override
  Future<void> scheduleLikedFoodsButtonTutorial() {
    return _preferences.setBool(_likedFoodsButtonTutorialPendingKey, true);
  }

  @override
  Future<void> completeLikedFoodsButtonTutorial() {
    return _preferences.setBool(_likedFoodsButtonTutorialPendingKey, false);
  }

  @override
  Future<bool> shouldShowRouletteTutorial() async {
    return await _preferences.getBool(_rouletteTutorialPendingKey) ?? false;
  }

  @override
  Future<void> scheduleRouletteTutorial() {
    return _preferences.setBool(_rouletteTutorialPendingKey, true);
  }

  @override
  Future<void> completeRouletteTutorial() {
    return _preferences.setBool(_rouletteTutorialPendingKey, false);
  }
}
