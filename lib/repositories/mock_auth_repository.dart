import '../models/auth_provider.dart';
import '../models/auth_session.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/history_usage_consent.dart';
import '../models/sign_up_profile.dart';
import '../models/sso_account.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';
import 'auth_repository.dart';
import 'history_usage_consent_repository.dart';

/// 테스트와 로컬 UI 확인용 인증 저장소입니다.
class MockAuthRepository
    implements AuthRepository, HistoryUsageConsentRepository {
  /// mock 인증 저장소를 만듭니다.
  const MockAuthRepository({this.isRegistered = false});

  /// 로그인 결과가 기존 회원인지 여부입니다.
  final bool isRegistered;

  static MemberRecommendationPreferences _recommendationPreferences =
      const MemberRecommendationPreferences(
        cuisineTypeCodes: ['KR'],
        categoryCodes: ['SOUP'],
      );
  static HistoryUsageConsent _historyUsageConsent = const HistoryUsageConsent(
    consented: true,
    policyVersion: 'privacy-v1',
    currentPolicyVersion: 'privacy-v1',
  );

  @override
  Future<HistoryUsageConsent> getHistoryUsageConsent() async =>
      _historyUsageConsent;

  @override
  Future<HistoryUsageConsent> updateHistoryUsageConsent({
    required bool consented,
    String? policyVersion,
  }) async {
    _historyUsageConsent = HistoryUsageConsent(
      consented: consented,
      policyVersion: consented
          ? policyVersion
          : _historyUsageConsent.policyVersion,
      currentPolicyVersion: _historyUsageConsent.currentPolicyVersion,
    );
    return _historyUsageConsent;
  }

  @override
  Future<UserProfile?> restoreSession() async => null;

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) async {
    final account = SsoAccount(
      provider: provider,
      externalId: 'mock-google-user',
      email: 'member@example.com',
      displayName: '회원 이름',
      idToken: 'mock-id-token',
    );

    return AuthSession(
      account: account,
      isRegistered: isRegistered,
      accessToken: isRegistered ? 'mock-access-token' : null,
      userProfile: isRegistered
          ? const UserProfile.signedIn(name: '회원 이름')
          : null,
    );
  }

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    return UserProfile.signedIn(
      name: profile.name,
      gender: profile.gender,
      birthYear: profile.birthYear,
    );
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    return UserProfile.signedIn(
      name: profile.name,
      gender: profile.gender,
      birthYear: profile.birthYear,
    );
  }

  @override
  Future<MemberRecommendationPreferences> getRecommendationPreferences() async {
    return _recommendationPreferences;
  }

  @override
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  ) async {
    _recommendationPreferences = preferences;
    return _recommendationPreferences;
  }

  @override
  Future<void> deleteAccount() async {}

  @override
  Future<void> signOut() async {}
}
