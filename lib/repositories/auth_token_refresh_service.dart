import 'dart:convert';

import '../config/api_config.dart';
import '../config/api_constants.dart';
import 'api_client.dart';
import 'auth_session_store.dart';

/// Refresh Token rotation과 갱신된 토큰 저장을 한 곳에서 관리합니다.
abstract interface class AuthTokenRefresher {
  Future<bool> refresh();
  Future<void> invalidate();
}

/// 백엔드 Refresh API를 사용해 인증 토큰을 갱신합니다.
class AuthTokenRefreshService implements AuthTokenRefresher {
  AuthTokenRefreshService({
    required ApiConfig apiConfig,
    required AuthSessionStore sessionStore,
    ApiClient? apiClient,
  }) : _apiConfig = apiConfig,
       _sessionStore = sessionStore,
       _apiClient = apiClient ?? const IoApiClient();

  final ApiConfig _apiConfig;
  final AuthSessionStore _sessionStore;
  final ApiClient _apiClient;
  Future<bool>? _refreshInFlight;
  int _generation = 0;

  /// 동시에 호출되더라도 하나의 Refresh 요청만 실행합니다.
  @override
  Future<bool> refresh() {
    final existing = _refreshInFlight;
    if (existing != null) return existing;
    late final Future<bool> tracked;
    tracked = _refreshTokens(_generation).whenComplete(() {
      if (identical(_refreshInFlight, tracked)) _refreshInFlight = null;
    });
    _refreshInFlight = tracked;
    return tracked;
  }

  @override
  Future<void> invalidate() async {
    _generation++;
    final invalidated = _refreshInFlight;
    _refreshInFlight = null;
    if (invalidated != null) await invalidated;
  }

  Future<bool> _refreshTokens(int generation) async {
    try {
      final refreshToken = await _sessionStore.readRefreshToken();
      if (refreshToken == null || refreshToken.isEmpty) {
        return _clearFailedSession(generation);
      }
      final response = await _apiClient.send(
        ApiRequest(
          method: ApiHttpMethod.post,
          uri: Uri.parse('${_apiConfig.baseUrl}/api/auth/sso/token/refresh'),
          jsonBody: {'refreshToken': refreshToken},
        ),
      );
      if (!response.isSuccessful) {
        return _clearFailedSession(generation);
      }
      final tokens = _parseTokenPair(response.body);
      if (tokens == null) {
        return _clearFailedSession(generation);
      }

      if (generation != _generation) return false;
      await _sessionStore.saveSession(
        accessToken: tokens.accessToken,
        refreshToken: tokens.refreshToken,
      );
      return true;
    } on ApiConnectionException {
      return _clearFailedSession(generation);
    } on ApiTimeoutException {
      return _clearFailedSession(generation);
    } on SessionStorageException {
      return _clearFailedSession(generation);
    }
  }

  ({String accessToken, String refreshToken})? _parseTokenPair(String body) {
    try {
      final decoded = jsonDecode(body);
      if (decoded is! Map<String, Object?>) return null;
      final accessToken = decoded['accessToken'];
      final refreshToken = decoded['refreshToken'];
      if (accessToken is! String ||
          accessToken.isEmpty ||
          refreshToken is! String ||
          refreshToken.isEmpty) {
        return null;
      }
      return (accessToken: accessToken, refreshToken: refreshToken);
    } on FormatException {
      return null;
    }
  }

  Future<bool> _clearFailedSession(int generation) async {
    if (generation == _generation) {
      try {
        await _sessionStore.clearSession();
      } on SessionStorageException {
        // Secure Storage tombstone이 남아 다음 자동 복원을 차단합니다.
      }
    }
    return false;
  }
}
