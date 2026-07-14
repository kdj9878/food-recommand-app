import 'dart:async';
import 'dart:convert';
import 'dart:developer' as developer;
import 'dart:io';

import '../config/api_config.dart';
import '../models/auth_provider.dart';
import '../models/auth_session.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/sign_up_profile.dart';
import '../models/sso_account.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';
import 'auth_repository.dart';
import 'auth_session_store.dart';
import 'auth_token_refresh_service.dart';
import 'authenticated_request_executor.dart';
import 'sso_authenticator.dart';

/// SSO SDK 인증 결과를 백엔드 회원 API와 연결하는 저장소입니다.
class ApiAuthRepository implements AuthRepository {
  /// API 인증 저장소를 만듭니다.
  ApiAuthRepository({
    required SsoAuthenticator authenticator,
    required this.deviceId,
    required this.platform,
    ApiConfig apiConfig = const ApiConfig(),
    required AuthSessionStore sessionStore,
    AuthTokenRefresher? tokenRefresher,
  }) : _authenticator = authenticator,
       _apiConfig = apiConfig,
       _sessionStore = sessionStore {
    _tokenRefresher =
        tokenRefresher ??
        AuthTokenRefreshService(
          apiConfig: apiConfig,
          sessionStore: sessionStore,
        );
    _authenticatedRequestExecutor = AuthenticatedRequestExecutor(
      sessionStore: sessionStore,
      tokenRefresher: _tokenRefresher,
    );
  }

  static const _requestTimeout = Duration(seconds: 5);

  final SsoAuthenticator _authenticator;
  final ApiConfig _apiConfig;
  final AuthSessionStore _sessionStore;
  late final AuthTokenRefresher _tokenRefresher;
  late final AuthenticatedRequestExecutor _authenticatedRequestExecutor;
  final String deviceId;
  final String platform;

  @override
  Future<UserProfile?> restoreSession() async {
    try {
      if (!await _tokenRefresher.refresh()) {
        return null;
      }
      final profile = await _getJson('/api/me/profile');
      return _userProfileFromJson(profile);
    } on SessionExpiredAuthException {
      return null;
    } on AuthException {
      throw const SessionRestoreException('로그인 상태를 복원할 수 없습니다.');
    }
  }

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) async {
    final account = await _authenticator.authenticate(provider);
    if (account == null) {
      throw const AuthException('로그인이 취소되었습니다.');
    }

    final response = await _postJson(
      '/api/auth/sso/${provider.id}/login',
      _accountJson(account),
    );

    final isRegistered = response['registered'];
    if (isRegistered is! bool) {
      throw const AuthException('로그인 응답 형식이 올바르지 않습니다.');
    }
    final accessToken = isRegistered ? _accessTokenFromJson(response) : null;
    if (accessToken != null) {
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
    final body = <String, Object?>{
      ..._accountJson(profile.account),
      'name': profile.name,
    };
    final gender = profile.gender;
    if (gender != null) {
      body['gender'] = gender;
    }
    final birthYear = profile.birthYear;
    if (birthYear != null) {
      body['birthYear'] = birthYear;
    }
    final response = await _postJson(
      '/api/auth/sso/${profile.account.provider.id}/signup',
      body,
    );
    await _saveSessionTokens(
      accessToken: _accessTokenFromJson(response),
      refreshToken: _refreshTokenFromJson(response),
    );

    return _userProfileFromJson(response);
  }

  @override
  Future<UserProfile> updateProfile(UpdateUserProfile profile) async {
    final response = await _patchJson('/api/me/profile', _profileJson(profile));

    return _userProfileFromJson(response);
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
  Future<void> deleteAccount() async {
    await _delete('/api/me');
    _sessionStore.clearAccessToken();
    await _runBestEffortCleanup(
      'invalidate refresh session',
      _tokenRefresher.invalidate,
    );
    await _runBestEffortCleanup(
      'clear local session',
      _sessionStore.clearSession,
    );
    await _runBestEffortCleanup(
      'sign out SSO provider',
      _authenticator.signOut,
    );
  }

  Future<void> _runBestEffortCleanup(
    String operation,
    Future<void> Function() cleanup,
  ) async {
    try {
      await cleanup();
    } on Object catch (error, stackTrace) {
      developer.log(
        'Account deletion cleanup failed: $operation',
        name: 'ApiAuthRepository',
        level: 900,
        error: error,
        stackTrace: stackTrace,
      );
    }
  }

  @override
  Future<void> signOut() async {
    String? refreshToken;
    try {
      refreshToken = await _sessionStore.readRefreshToken();
    } on SessionStorageException {
      refreshToken = null;
    }
    _sessionStore.clearAccessToken();
    try {
      await _tokenRefresher.invalidate();
      try {
        await _sessionStore.clearSession();
      } on SessionStorageException {
        // tombstone이 기록된 경우 다음 자동 복원은 차단됩니다.
      }
      if (refreshToken != null) {
        await _postJson('/api/auth/sso/logout', {'refreshToken': refreshToken});
      }
    } on AuthException {
      // 로컬 로그아웃은 서버 연결 실패와 관계없이 완료합니다.
    } finally {
      try {
        await _sessionStore.clearSession();
      } on SessionStorageException {
        // Access Token 제거 및 tombstone 기록을 우선 보장합니다.
      }
      await _authenticator.signOut();
    }
  }

  Map<String, Object?> _accountJson(SsoAccount account) {
    return {
      'externalId': account.externalId,
      'email': account.email,
      'displayName': account.displayName,
      'idToken': account.idToken,
      'deviceId': deviceId,
      'platform': platform,
    };
  }

  Map<String, Object?> _profileJson(UpdateUserProfile profile) {
    final body = <String, Object?>{'name': profile.name};
    final gender = profile.gender;
    if (gender != null) {
      body['gender'] = gender;
    }
    final birthYear = profile.birthYear;
    if (birthYear != null) {
      body['birthYear'] = birthYear;
    }
    return body;
  }

  Future<Map<String, Object?>> _postJson(
    String path,
    Map<String, Object?> body,
  ) async {
    return _sendJsonObject(
      method: 'POST',
      path: path,
      body: body,
      failureMessage: '인증 서버 요청에 실패했습니다.',
      invalidResponseMessage: '인증 응답 형식이 올바르지 않습니다.',
    );
  }

  Future<Map<String, Object?>> _patchJson(
    String path,
    Map<String, Object?> body,
  ) async {
    return _sendJsonObject(
      method: 'PATCH',
      path: path,
      body: body,
      failureMessage: '프로필 변경 요청에 실패했습니다.',
      invalidResponseMessage: '프로필 변경 응답 형식이 올바르지 않습니다.',
      authorized: true,
    );
  }

  Future<Map<String, Object?>> _getJson(String path) {
    return _sendJsonObject(
      method: 'GET',
      path: path,
      failureMessage: '프로필 정보를 불러오지 못했습니다.',
      invalidResponseMessage: '프로필 응답 형식이 올바르지 않습니다.',
      authorized: true,
    );
  }

  Future<void> _delete(String path) async {
    await _sendJson(
      method: 'DELETE',
      path: path,
      failureMessage: '회원 탈퇴 요청에 실패했습니다.',
      authorized: true,
    );
  }

  Future<Map<String, Object?>> _sendJsonObject({
    required String method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    required String invalidResponseMessage,
    bool authorized = false,
  }) async {
    final responseBody = await _sendJson(
      method: method,
      path: path,
      body: body,
      failureMessage: failureMessage,
      authorized: authorized,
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

  Future<String> _sendJson({
    required String method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    bool authorized = false,
  }) async {
    if (authorized) {
      try {
        return await _authenticatedRequestExecutor.execute(
          (accessToken) => _sendJsonAttempt(
            method: method,
            path: path,
            body: body,
            failureMessage: failureMessage,
            accessToken: accessToken,
          ),
        );
      } on SessionExpiredException {
        throw const SessionExpiredAuthException();
      } on SessionRefreshException {
        throw const AuthException('로그인 세션을 갱신할 수 없습니다.');
      }
    }
    return _sendJsonAttempt(
      method: method,
      path: path,
      body: body,
      failureMessage: failureMessage,
    );
  }

  Future<String> _sendJsonAttempt({
    required String method,
    required String path,
    Map<String, Object?>? body,
    required String failureMessage,
    String? accessToken,
  }) async {
    final client = HttpClient();
    client.connectionTimeout = _requestTimeout;
    try {
      final request = await _openJsonRequest(client, method, path);
      if (accessToken != null) {
        request.headers.set(
          HttpHeaders.authorizationHeader,
          'Bearer $accessToken',
        );
      }
      if (body != null) {
        request.headers.contentType = ContentType.json;
        request.write(jsonEncode(body));
      }

      final response = await request.close().timeout(_requestTimeout);
      final responseBody = await response
          .transform(utf8.decoder)
          .join()
          .timeout(_requestTimeout);

      if (response.statusCode == HttpStatus.unauthorized &&
          accessToken != null) {
        throw const UnauthorizedRequestException();
      }
      if (response.statusCode < 200 || response.statusCode >= 300) {
        final message = responseBody.trim().isEmpty
            ? '$failureMessage (${response.statusCode})'
            : '$failureMessage (${response.statusCode}) $responseBody';
        throw AuthException(message);
      }
      return responseBody;
    } on SocketException {
      throw const AuthException('인증 서버에 연결할 수 없습니다.');
    } on TimeoutException {
      throw const AuthException('인증 서버 응답이 지연되고 있습니다.');
    } finally {
      client.close(force: true);
    }
  }

  Future<HttpClientRequest> _openJsonRequest(
    HttpClient client,
    String method,
    String path,
  ) {
    final uri = Uri.parse('${_apiConfig.baseUrl}$path');
    return switch (method) {
      'GET' => client.getUrl(uri).timeout(_requestTimeout),
      'POST' => client.postUrl(uri).timeout(_requestTimeout),
      'PATCH' => client.patchUrl(uri).timeout(_requestTimeout),
      'DELETE' => client.deleteUrl(uri).timeout(_requestTimeout),
      _ => throw ArgumentError.value(method, 'method'),
    };
  }

  UserProfile _userProfileFromJson(Map<String, Object?> json) {
    final name = json['name'];
    if (name is! String || name.trim().isEmpty) {
      throw const AuthException('회원 프로필 응답 형식이 올바르지 않습니다.');
    }

    final gender = json['gender'];
    final birthYear = json['birthYear'];

    return UserProfile.signedIn(
      name: name,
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

  List<String> _stringListFromJson(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is! List) {
      throw const AuthException('추천 음식 설정 응답 형식이 올바르지 않습니다.');
    }
    return value.map((item) {
      if (item is! String) {
        throw const AuthException('추천 음식 설정 응답 형식이 올바르지 않습니다.');
      }
      return item;
    }).toList();
  }

  String _accessTokenFromJson(Map<String, Object?> json) {
    final accessToken = json['accessToken'];
    if (accessToken is! String || accessToken.trim().isEmpty) {
      throw const AuthException('인증 토큰 응답 형식이 올바르지 않습니다.');
    }
    return accessToken;
  }

  String _refreshTokenFromJson(Map<String, Object?> json) {
    final token = json['refreshToken'];
    if (token is! String || token.trim().isEmpty) {
      throw const AuthException('Refresh token 응답 형식이 올바르지 않습니다.');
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
      throw const AuthException('로그인 정보를 안전하게 저장할 수 없습니다.');
    }
  }
}
