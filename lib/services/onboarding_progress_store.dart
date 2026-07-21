import 'package:shared_preferences/shared_preferences.dart';

/// 온보딩과 추천 카드 제스처 안내의 노출 상태를 저장합니다.
abstract interface class OnboardingProgressStore {
  Future<bool> shouldShowOnboarding();

  Future<void> completeOnboarding();

  Future<bool> shouldShowGestureHint();

  Future<void> completeGestureHint();

  Future<bool> shouldShowLikeTutorial();

  Future<void> completeLikeTutorial();

  Future<bool> shouldShowRouletteTutorial();

  Future<void> scheduleRouletteTutorial();

  Future<void> completeRouletteTutorial();
}

/// 기기의 일반 설정 저장소에 온보딩 진행 상태를 보관합니다.
class SharedPreferencesOnboardingProgressStore
    implements OnboardingProgressStore {
  SharedPreferencesOnboardingProgressStore({
    SharedPreferencesAsync? preferences,
  }) : _preferences = preferences ?? SharedPreferencesAsync();

  static const currentOnboardingVersion = 2;
  static const _onboardingVersionKey = 'completed_onboarding_version';
  static const _gestureHintCompletedKey =
      'completed_recommendation_gesture_hint';
  static const _likeTutorialCompletedKey = 'completed_like_tutorial';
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
