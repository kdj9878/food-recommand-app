import '../l10n/l10n.dart';
import '../services/app_language_controller.dart';

import 'dart:convert';
import 'dart:developer' as developer;
import 'dart:io';

import '../config/api_config.dart';
import '../config/api_constants.dart';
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
import 'api_client.dart';
import 'auth_session_store.dart';
import 'auth_token_refresh_service.dart';
import 'authenticated_request_executor.dart';
import 'history_usage_consent_repository.dart';
import 'privacy_consent_repository.dart';
import 'sso_authenticator.dart';

/// SSO SDK 인증 결과를 백엔드 회원 API와 연결하는 저장소.
class ApiAuthRepository
    implements
        AuthRepository,
        HistoryUsageConsentRepository,
        PrivacyConsentRepository {
  /// API 인증 저장소를 생성
  ApiAuthRepository({
    required SsoAuthenticator authenticator,
    required String deviceId,
    required this.platform,
    ApiConfig apiConfig = const ApiConfig(),
    required AuthSessionStore sessionStore,
    AuthTokenRefresher? tokenRefresher,
    ApiClient? apiClient,
    Future<void> Function()? clearPendingBehaviorEvents,
  }) : _authenticator = authenticator,
       _deviceId = deviceId,
       _apiConfig = apiConfig,
       _sessionStore = sessionStore,
       _apiClient = apiClient ?? const IoApiClient(),
       _clearPendingBehaviorEvents = clearPendingBehaviorEvents {
    _tokenRefresher =
        tokenRefresher ??
        AuthTokenRefreshService(
          apiConfig: apiConfig,
          sessionStore: sessionStore,
          apiClient: _apiClient,
        );
    _authenticatedRequestExecutor = AuthenticatedRequestExecutor(
      sessionStore: sessionStore,
      tokenRefresher: _tokenRefresher,
    );
  }

  final SsoAuthenticator _authenticator;
  final ApiConfig _apiConfig;
  final AuthSessionStore _sessionStore;
  final ApiClient _apiClient;
  final Future<void> Function()? _clearPendingBehaviorEvents;
  late final AuthTokenRefresher _tokenRefresher;
  late final AuthenticatedRequestExecutor _authenticatedRequestExecutor;

  /// 서버 인증 세션과 연결할 앱 설치 기기 ID
  String _deviceId;

  /// 인증 요청을 보낸 운영체제 이름
  final String platform;

  @override
  /// 저장된 Refresh Token을 회전한 뒤 서버 프로필로 로그인 상태를 복원
  ///
  /// 복원할 세션이 없거나 만료됐으면 `null`을 반환함 네트워크·응답 형식
  /// 오류처럼 재시도가 가능한 실패는 [SessionRestoreException]으로 변환함
  Future<UserProfile?> restoreSession() async {
    try {
      if (!await _tokenRefresher.refresh()) {
        return null;
      }
      final profile = await _getJson('/api/me/profile');
      return _userProfileFromJson(profile);
    } on SessionExpiredAuthException {
      // 정상적인 세션 만료는 앱 시작 실패가 아니라 게스트 전환으로 처리
      return null;
    } on AuthException {
      throw SessionRestoreException(appL10n.sessionRestoreFailed);
    }
  }

  @override
  /// SSO 인증 결과로 서버 로그인을 수행하고 가입 여부와 세션을 반환
  ///
  /// 기존 회원인 경우에만 토큰을 저장함 미가입 계정은 SSO 계정 정보만
  /// 담아 반환해 회원가입 화면이 이어서 프로필을 입력할 수 있게 함
  Future<AuthSession> signInWithProvider(AuthProvider provider) async {
    final account = await _authenticator.authenticate(provider);
    if (account == null) {
      // 사용자가 SSO 화면을 닫은 경우 서버 요청이나 세션 변경을 수행하지 않음
      throw const AuthCanceledException();
    }

    final response = await _postJson(
      '/api/auth/sso/${provider.id}/login',
      _accountJson(account),
    );

    final isRegistered = response['registered'];
    if (isRegistered is! bool) {
      throw AuthException(appL10n.loginFailed);
    }
    final accessToken = isRegistered ? _accessTokenFromJson(response) : null;
    if (accessToken != null) {
      // 두 토큰을 모두 검증한 뒤 저장해 불완전한 로그인 세션 생성을 방지
      await _saveSessionTokens(
        accessToken: accessToken,
        refreshToken: _refreshTokenFromJson(response),
      );
    }

    return AuthSession(
      account: account,
      isRegistered: isRegistered,
      accessToken: accessToken,
      userProfile: isRegistered ? _userProfileFromJson(response) : null,
    );
  }

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    final language =
        profile.presentationLanguage ??
        AppLanguageController.instance.languageCode;
    var account = profile.account;
    Map<String, Object?> response;
    try {
      response = await _signUp(
        account,
        profile.requiredConsentDocumentIds,
        language,
      );
    } on _ApiResponseAuthException catch (error) {
      if (account.provider.id != AuthProvider.apple.id ||
          error.statusCode != HttpStatus.unauthorized) {
        rethrow;
      }
      // Apple authorization code 만료 시 새 인증 결과로 가입을 한 번만 재시도
      final refreshedAccount = await _authenticator.authenticate(
        AuthProvider.apple,
      );
      if (refreshedAccount == null) {
        throw const AuthCanceledException();
      }
      account = refreshedAccount;
      response = await _signUp(
        account,
        profile.requiredConsentDocumentIds,
        language,
      );
    }
    await _saveSessionTokens(
      accessToken: _accessTokenFromJson(response),
      refreshToken: _refreshTokenFromJson(response),
    );

    return _userProfileFromJson(response);
  }

  Future<Map<String, Object?>> _signUp(
    SsoAccount account,
    List<String> requiredConsentDocumentIds,
    String presentationLanguage,
  ) {
    return _postJson(
      '/api/auth/sso/${account.provider.id}/signup',
      {
        ..._accountJson(account),
        'requiredConsentDocumentIds': requiredConsentDocumentIds,
      },
      languageCode: presentationLanguage,
    );
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    final response = await _patchJson('/api/me/profile', _profileJson(profile));

    return _userProfileFromJson(response);
  }

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) async {
    if (!agreed) {
      // 서버 동의 철회 트랜잭션에서 두 값이 삭제된 결과를 로컬에 즉시 반영
      return const UserProfile.signedIn();
    }
    final googleProfile = await _authenticator.requestGoogleProfileData();
    return updateProfile(
      UpdateUserProfile(
        gender: googleProfile.gender,
        birthYear: googleProfile.birthYear,
      ),
    );
  }

  @override
  Future<MemberRecommendationPreferences> getRecommendationPreferences() async {
    final response = await _getJson(
      '/api/me/profile/recommendation-preferences',
    );

    return _recommendationPreferencesFromJson(response);
  }

  @override
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  ) async {
    final response =
        await _patchJson('/api/me/profile/recommendation-preferences', {
          'cuisineTypeCodes': preferences.cuisineTypeCodes,
          'categoryCodes': preferences.categoryCodes,
        });

    return _recommendationPreferencesFromJson(response);
  }

  @override
  Future<HistoryUsageConsent> getHistoryUsageConsent() async {
    final response = await _getJson('/api/me/privacy/history-usage-consent');
    return _historyUsageConsentFromJson(response);
  }

  @override
  Future<HistoryUsageConsent> updateHistoryUsageConsent({
    required bool consented,
    String? policyVersion,
  }) async {
    final response = await _sendJsonObject(
      method: ApiHttpMethod.put,
      path: '/api/me/privacy/history-usage-consent',
      body: {'consented': consented, 'policyVersion': policyVersion},
      failureMessage: appL10n.historyConsentUpdateFailed,
      invalidResponseMessage: appL10n.historyConsentLoadFailed,
      authorized: true,
    );
    final result = _historyUsageConsentFromJson(response);
    if (!result.consented) {
      await _clearPendingBehaviorEvents?.call();
    }
    return result;
  }

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async {
    final response = await _sendJsonList(
      method: ApiHttpMethod.get,
      path: '/api/privacy/consent-documents',
      failureMessage: appL10n.consentDocumentsFailed,
      invalidResponseMessage: appL10n.consentDocumentsRetry,
    );
    return response.map(_consentDocumentFromJson).toList(growable: false);
  }

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async {
    final response = await _sendJsonList(
      method: ApiHttpMethod.get,
      path: '/api/me/privacy/required-consents',
      failureMessage: appL10n.requiredDocumentsFailed,
      invalidResponseMessage: appL10n.requiredDocumentsRetry,
      authorized: true,
    );
    return response.map(_consentDocumentFromJson).toList(growable: false);
  }

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {
    await _sendJson(
      method: ApiHttpMethod.put,
      path: '/api/me/privacy/required-consents',
      body: {'documentIds': documentIds.toList(growable: false)},
      failureMessage: appL10n.requiredConsentSaveFailed,
      authorized: true,
    );
  }

  @override
  Future<List<OptionalConsent>> getOptionalConsents() async {
    final response = await _sendJsonList(
      method: ApiHttpMethod.get,
      path: '/api/me/privacy/optional-consents',
      failureMessage: appL10n.optionalConsentsFailed,
      invalidResponseMessage: appL10n.optionalConsentsRetry,
      authorized: true,
    );
    return response.map(_optionalConsentFromJson).toList(growable: false);
  }

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
    String? presentationLanguage,
  }) async {
    final encodedDocumentId = Uri.encodeComponent(documentId);
    final response = await _sendJsonObject(
      method: ApiHttpMethod.put,
      path: '/api/me/privacy/optional-consents/$encodedDocumentId',
      languageCode: presentationLanguage,
      body: {'agreed': agreed},
      failureMessage: appL10n.optionalConsentUpdateFailed,
      invalidResponseMessage: appL10n.optionalConsentsRetry,
      authorized: true,
    );
    return _optionalConsentFromJson(response);
  }

  @override
  /// 서버 회원과 연관 데이터를 삭제한 뒤 모든 로컬 인증 상태를 정리
  ///
  /// 서버 삭제가 실패하면 로컬 세션은 유지해 사용자가 다시 재시도 가능
  /// 서버 삭제가 성공한 뒤의 로컬 정리는 일부 실패해도 나머지 작업을 계속함
  Future<void> deleteAccount() async {
    await _delete('/api/me');
    await _clearLocalAuthentication('account deletion');
    await _resetDeviceIdAfterAccountDeletion();
  }

  /// 탈퇴한 회원과 이후 로그인 회원을 분리하기 위한 설치 기기 ID 교체
  Future<void> _resetDeviceIdAfterAccountDeletion() async {
    try {
      _deviceId = await _sessionStore.resetDeviceId();
    } on Object catch (error, stackTrace) {
      developer.log(
        'Authentication cleanup failed (account deletion): reset device ID',
        name: 'ApiAuthRepository',
        level: 900,
        error: error,
        stackTrace: stackTrace,
      );
    }
  }

  Future<void> _clearLocalAuthentication(String reason) async {
    // 이후 API 요청이 삭제 예정 토큰을 사용하는 것을 먼저 차단
    _sessionStore.clearAccessToken();
    await _runBestEffortCleanup(
      reason,
      'invalidate refresh session',
      _tokenRefresher.invalidate,
    );
    await _runBestEffortCleanup(
      reason,
      'clear local session',
      _sessionStore.clearSession,
    );
    final clearPendingBehaviorEvents = _clearPendingBehaviorEvents;
    if (clearPendingBehaviorEvents != null) {
      // 다른 회원 로그인에서 이전 회원의 행동 이벤트가 전송되지 않도록 제거
      await _runBestEffortCleanup(
        reason,
        'clear pending behavior events',
        clearPendingBehaviorEvents,
      );
    }
    await _runBestEffortCleanup(
      reason,
      'sign out SSO provider',
      _authenticator.signOut,
    );
  }

  Future<void> _runBestEffortCleanup(
    String reason,
    String operation,
    Future<void> Function() cleanup,
  ) async {
    try {
      await cleanup();
    } on Object catch (error, stackTrace) {
      developer.log(
        'Authentication cleanup failed ($reason): $operation',
        name: 'ApiAuthRepository',
        level: 900,
        error: error,
        stackTrace: stackTrace,
      );
    }
  }

  @override
  /// 로컬 인증 상태를 먼저 해제하고 기존 Refresh Token을 서버에서 폐기
  ///
  /// 로그아웃 UX는 서버 응답에 의존하지 않음 서버 폐기 실패는 기록만 남기며,
  /// 이미 읽어 둔 Refresh Token으로 최선의 폐기 요청을 시도함
  Future<void> signOut() async {
    String? refreshToken;
    try {
      refreshToken = await _sessionStore.readRefreshToken();
    } on SessionStorageException {
      // 저장소를 읽지 못해도 로컬 로그아웃 작업은 계속 진행
      refreshToken = null;
    }

    await _clearLocalAuthentication('sign out');
    if (refreshToken != null) {
      await _runBestEffortCleanup(
        'sign out',
        'revoke server refresh session',
        () => _postJson('/api/auth/sso/logout', {'refreshToken': refreshToken}),
      );
    }
  }

  Map<String, Object?> _accountJson(SsoAccount account) {
    final body = <String, Object?>{
      'idToken': account.idToken,
      'deviceId': _deviceId,
      'platform': platform,
    };
    final authorizationCode = account.authorizationCode;
    if (authorizationCode != null) {
      body['authorizationCode'] = authorizationCode;
    }
    final rawNonce = account.rawNonce;
    if (rawNonce != null) {
      body['rawNonce'] = rawNonce;
    }
    return body;
  }

  Map<String, Object?> _profileJson(UpdateUserProfile profile) {
    return {'gender': profile.gender, 'birthYear': profile.birthYear};
  }

  Future<Map<String, Object?>> _postJson(
    String path,
    Map<String, Object?> body, {
    String? languageCode,
  }) async {
    return _sendJsonObject(
      method: ApiHttpMethod.post,
      path: path,
      body: body,
      failureMessage: appL10n.requestFailedShort,
      invalidResponseMessage: appL10n.loginFailed,
      languageCode: languageCode,
    );
  }

  Future<Map<String, Object?>> _patchJson(
    String path,
    Map<String, Object?> body,
  ) async {
    return _sendJsonObject(
      method: ApiHttpMethod.patch,
      path: path,
      body: body,
      failureMessage: appL10n.profileUpdateRequestFailed,
      invalidResponseMessage: appL10n.profileUpdateRetry,
      authorized: true,
    );
  }

  Future<Map<String, Object?>> _getJson(String path) {
    return _sendJsonObject(
      method: ApiHttpMethod.get,
      path: path,
      failureMessage: appL10n.profileLoadFailed,
      invalidResponseMessage: appL10n.profileLoadRetry,
      authorized: true,
    );
  }

  Future<void> _delete(String path) async {
    await _sendJson(
      method: ApiHttpMethod.delete,
      path: path,
      failureMessage: appL10n.accountDeletionFailed,
      authorized: true,
    );
  }

  Future<Map<String, Object?>> _sendJsonObject({
    required ApiHttpMethod method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    required String invalidResponseMessage,
    bool authorized = false,
    String? languageCode,
  }) async {
    final responseBody = await _sendJson(
      method: method,
      path: path,
      body: body,
      failureMessage: failureMessage,
      authorized: authorized,
      languageCode: languageCode,
    );
    try {
      final decoded = jsonDecode(responseBody);
      if (decoded is! Map<String, Object?>) {
        throw AuthException(invalidResponseMessage);
      }
      return decoded;
    } on FormatException {
      throw AuthException(invalidResponseMessage);
    }
  }

  Future<List<Map<String, Object?>>> _sendJsonList({
    required ApiHttpMethod method,
    required String path,
    required String failureMessage,
    required String invalidResponseMessage,
    bool authorized = false,
  }) async {
    final responseBody = await _sendJson(
      method: method,
      path: path,
      failureMessage: failureMessage,
      authorized: authorized,
    );
    try {
      final decoded = jsonDecode(responseBody);
      if (decoded is! List) {
        throw AuthException(invalidResponseMessage);
      }
      return decoded
          .map((item) {
            if (item is! Map<String, Object?>) {
              throw AuthException(invalidResponseMessage);
            }
            return item;
          })
          .toList(growable: false);
    } on FormatException {
      throw AuthException(invalidResponseMessage);
    }
  }

  Future<String> _sendJson({
    required ApiHttpMethod method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    bool authorized = false,
    String? languageCode,
  }) async {
    final requestLanguage =
        languageCode ?? AppLanguageController.instance.languageCode;
    if (!const {'ko', 'ja'}.contains(requestLanguage)) {
      throw ArgumentError.value(requestLanguage, 'languageCode');
    }
    if (authorized) {
      try {
        return await _authenticatedRequestExecutor.execute(
          (accessToken) => _sendJsonAttempt(
            method: method,
            path: path,
            body: body,
            failureMessage: failureMessage,
            accessToken: accessToken,
            languageCode: requestLanguage,
          ),
        );
      } on SessionExpiredException {
        throw const SessionExpiredAuthException();
      } on SessionRefreshException {
        throw AuthException(appL10n.loginRequiredAgain);
      }
    }
    return _sendJsonAttempt(
      method: method,
      path: path,
      body: body,
      failureMessage: failureMessage,
      languageCode: requestLanguage,
    );
  }

  Future<String> _sendJsonAttempt({
    required ApiHttpMethod method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    String? accessToken,
    String? languageCode,
  }) async {
    final generation = AppLanguageController.instance.generation;
    try {
      final response = await _apiClient.send(
        ApiRequest(
          method: method,
          uri: Uri.parse('${_apiConfig.baseUrl}$path'),
          accessToken: accessToken,
          jsonBody: body,
          languageCode: languageCode,
        ),
      );
      final responseBody = response.body;

      if (response.statusCode == HttpStatus.unauthorized &&
          accessToken != null) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        // 서버 응답 본문에는 내부 인증 실패 사유가 포함될 수 있어 표시 대상에서 제외
        final message = appL10n.retryMessage(
          generation == AppLanguageController.instance.generation
              ? failureMessage
              : appL10n.requestFailedShort,
        );
        developer.log(
          'request_failed: method=${method.value}, path=$path, '
          'status=${response.statusCode}',
          name: 'auth.api',
          level: 900,
        );
        throw _ApiResponseAuthException(response.statusCode, message);
      }
      return responseBody;
    } on ApiConnectionException {
      throw AuthException(appL10n.requestFailed);
    } on ApiTimeoutException {
      throw AuthException(appL10n.requestFailed);
    }
  }

  UserProfile _userProfileFromJson(Map<String, Object?> json) {
    final gender = json['gender'];
    final birthYear = json['birthYear'];

    return UserProfile.signedIn(
      gender: gender is String && gender.isNotEmpty ? gender : null,
      birthYear: birthYear is int ? birthYear : null,
    );
  }

  MemberRecommendationPreferences _recommendationPreferencesFromJson(
    Map<String, Object?> json,
  ) {
    return MemberRecommendationPreferences(
      cuisineTypeCodes: _stringListFromJson(json, 'cuisineTypeCodes'),
      categoryCodes: _stringListFromJson(json, 'categoryCodes'),
    );
  }

  HistoryUsageConsent _historyUsageConsentFromJson(Map<String, Object?> json) {
    final consented = json['consented'];
    final currentPolicyVersion = json['currentPolicyVersion'];
    if (consented is! bool || currentPolicyVersion is! String) {
      throw AuthException(appL10n.historyConsentLoadFailed);
    }
    DateTime? date(String key) {
      final value = json[key];
      return value is String ? DateTime.tryParse(value) : null;
    }

    return HistoryUsageConsent(
      consented: consented,
      policyVersion: json['policyVersion'] as String?,
      currentPolicyVersion: currentPolicyVersion,
      agreedAt: date('agreedAt'),
      withdrawnAt: date('withdrawnAt'),
      updatedAt: date('updatedAt'),
    );
  }

  ConsentDocument _consentDocumentFromJson(Map<String, Object?> json) {
    final id = _requiredString(json, 'id');
    final type = _consentTypeFromJson(json);
    final version = _requiredString(json, 'version');
    final title = _requiredString(json, 'title');
    final required = json['required'];
    final effectiveAt = _dateTimeFromJson(json, 'effectiveAt');
    final contentUrl = _httpsUriFromJson(json, 'contentUrl');
    if (required is! bool) {
      throw AuthException(appL10n.consentDocumentsRetry);
    }
    return ConsentDocument(
      id: id,
      type: type,
      version: version,
      title: title,
      required: required,
      effectiveAt: effectiveAt,
      contentUrl: contentUrl,
    );
  }

  OptionalConsent _optionalConsentFromJson(Map<String, Object?> json) {
    final agreed = json['agreed'];
    if (agreed is! bool) {
      throw AuthException(appL10n.optionalConsentsRetry);
    }
    return OptionalConsent(
      documentId: _requiredString(json, 'documentId'),
      type: _consentTypeFromJson(json),
      version: _requiredString(json, 'version'),
      title: _requiredString(json, 'title'),
      contentUrl: _httpsUriFromJson(json, 'contentUrl'),
      effectiveAt: _dateTimeFromJson(json, 'effectiveAt'),
      agreed: agreed,
      decidedAt: _nullableDateTimeFromJson(json, 'decidedAt'),
    );
  }

  ConsentType _consentTypeFromJson(Map<String, Object?> json) {
    final value = json['type'];
    final type = value is String ? ConsentType.tryParse(value) : null;
    if (type == null) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    return type;
  }

  String _requiredString(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is! String || value.trim().isEmpty) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    return value;
  }

  DateTime _dateTimeFromJson(Map<String, Object?> json, String key) {
    final value = _nullableDateTimeFromJson(json, key);
    if (value == null) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    return value;
  }

  DateTime? _nullableDateTimeFromJson(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value == null) {
      return null;
    }
    if (value is! String) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    final date = DateTime.tryParse(value);
    if (date == null) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    return date;
  }

  Uri _httpsUriFromJson(Map<String, Object?> json, String key) {
    final value = _requiredString(json, key);
    final uri = Uri.tryParse(value);
    if (uri == null || uri.scheme != 'https' || uri.host.isEmpty) {
      throw AuthException(appL10n.consentLoadRetry);
    }
    return uri;
  }

  List<String> _stringListFromJson(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is! List) {
      throw AuthException(appL10n.preferencesLoadFailed);
    }
    return value.map((item) {
      if (item is! String) {
        throw AuthException(appL10n.preferencesLoadFailed);
      }
      return item;
    }).toList();
  }

  String _accessTokenFromJson(Map<String, Object?> json) {
    final accessToken = json['accessToken'];
    if (accessToken is! String || accessToken.trim().isEmpty) {
      throw AuthException(appL10n.loginFailed);
    }
    return accessToken;
  }

  String _refreshTokenFromJson(Map<String, Object?> json) {
    final token = json['refreshToken'];
    if (token is! String || token.trim().isEmpty) {
      throw AuthException(appL10n.loginFailed);
    }
    return token;
  }

  Future<void> _saveSessionTokens({
    required String accessToken,
    required String refreshToken,
  }) async {
    try {
      await _sessionStore.saveSession(
        accessToken: accessToken,
        refreshToken: refreshToken,
      );
    } on SessionStorageException {
      throw AuthException(appL10n.loginStorageFailed);
    }
  }
}

class _ApiResponseAuthException extends AuthException {
  const _ApiResponseAuthException(this.statusCode, super.message);

  final int statusCode;
}
