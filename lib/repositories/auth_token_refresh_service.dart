import 'dart:convert';

import '../config/api_config.dart';
import '../config/api_constants.dart';
import 'api_client.dart';
import 'auth_session_store.dart';

/// Refresh Token rotation과 갱신된 토큰 저장을 한 곳에서 관리.
abstract interface class AuthTokenRefresher {
  /// Refresh Token으로 세션을 갱신하고 성공 여부를 반환
  ///
  /// 버전 정책이 갱신을 거부하면 인증 정보를 유지하고 [AppUpdateRequiredException] 발생
  Future<bool> refresh();

  /// 진행 중이거나 저장된 토큰 갱신 세대를 무효화
  Future<void> invalidate();
}

/// 백엔드 Refresh API를 사용해 인증 토큰을 갱신.
class AuthTokenRefreshService implements AuthTokenRefresher {
  /// API 설정과 세션 저장소를 연결하는 토큰 갱신 서비스 생성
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

  /// 저장된 Refresh Token으로 인증 토큰 쌍을 회전
  ///
  /// 동시에 호출되면 진행 중인 Future를 공유함 토큰 부재, 서버 오류,
  /// 응답 형식 오류, 저장 실패는 세션을 정리하고 `false`로 반환함
  /// HTTP 426은 세션을 유지하고 [AppUpdateRequiredException]으로 전달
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
  /// 이후 완료되는 이전 갱신 결과가 세션을 덮어쓰지 않도록 무효화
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
        // 토큰이 없는 상태도 자동 로그인 불가 상태로 통일해 잔여 세션을 정리
        return _clearFailedSession(generation);
      }
      final response = await _apiClient.send(
        ApiRequest(
          method: ApiHttpMethod.post,
          uri: Uri.parse('${_apiConfig.baseUrl}/api/auth/sso/token/refresh'),
          jsonBody: {'refreshToken': refreshToken},
        ),
      );
      if (response.statusCode == 426) {
        // 앱 호환성 거부는 유효한 Refresh Token의 만료를 의미하지 않는 응답
        if (generation != _generation) return false;
        throw const AppUpdateRequiredException();
      }
      if (!response.isSuccessful) {
        // 만료 또는 서버 오류 응답의 Refresh Token을 반복 사용하지 않음
        return _clearFailedSession(generation);
      }
      final tokens = _parseTokenPair(response.body);
      if (tokens == null) {
        // 불완전한 토큰 쌍은 저장하지 않고 기존 세션까지 폐기
        return _clearFailedSession(generation);
      }

      if (generation != _generation) {
        // 요청 도중 로그아웃됐다면 늦은 응답으로 세션을 되살리지 않음
        return false;
      }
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
        // Secure Storage tombstone을 유지해 다음 자동 복원 차단
      }
    }
    return false;
  }
}
