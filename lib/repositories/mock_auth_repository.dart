import '../l10n/l10n.dart';

import '../models/auth_provider.dart';
import '../models/auth_session.dart';
import '../models/consent_document.dart';
import '../models/consent_type.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/history_usage_consent.dart';
import '../models/optional_consent.dart';
import '../models/sign_up_profile.dart';
import '../models/sso_account.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';
import 'auth_repository.dart';
import 'history_usage_consent_repository.dart';

/// 테스트와 로컬 UI 확인용 인증 저장소.
class MockAuthRepository
    implements AuthRepository, HistoryUsageConsentRepository {
  /// mock 인증 저장소를 생성
  const MockAuthRepository({this.isRegistered = false});

  /// 로그인 결과가 기존 회원인지 여부.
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
  static List<ConsentDocument> get _consentDocuments => [
    ConsentDocument(
      id: 'mock-service-terms-v1',
      type: ConsentType.serviceTerms,
      version: 'terms-v1',
      title: appL10n.serviceTerms,
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/terms'),
    ),
    ConsentDocument(
      id: 'mock-privacy-policy-v1',
      type: ConsentType.privacyProcessing,
      version: '2026-09-01',
      title: appL10n.privacyPolicy,
      required: true,
      effectiveAt: DateTime.utc(2026, 9),
      contentUrl: Uri.parse('https://example.com/privacy'),
    ),
    ConsentDocument(
      id: 'mock-history-usage-v1',
      type: ConsentType.historyUsage,
      version: 'privacy-v1',
      title: appL10n.historyUsage,
      required: false,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/privacy/history'),
    ),
  ];

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async =>
      List.unmodifiable(_consentDocuments);

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async => const [];

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {}

  @override
  Future<List<OptionalConsent>> getOptionalConsents() async => const [];

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
    String? presentationLanguage,
  }) async {
    final document = _consentDocuments.singleWhere(
      (candidate) => candidate.id == documentId,
    );
    return OptionalConsent(
      documentId: document.id,
      type: document.type,
      version: document.version,
      title: document.title,
      contentUrl: document.contentUrl,
      effectiveAt: document.effectiveAt,
      agreed: agreed,
      decidedAt: DateTime.now().toUtc(),
    );
  }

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
    final account = SsoAccount(provider: provider, idToken: 'mock-id-token');

    return AuthSession(
      account: account,
      isRegistered: isRegistered,
      accessToken: isRegistered ? 'mock-access-token' : null,
      userProfile: isRegistered ? const UserProfile.signedIn() : null,
    );
  }

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    return UserProfile.signedIn(gender: null, birthYear: null);
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    return UserProfile.signedIn(
      gender: profile.gender,
      birthYear: profile.birthYear,
    );
  }

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) async {
    return UserProfile.signedIn(
      gender: agreed ? 'M' : null,
      birthYear: agreed ? 2000 : null,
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
