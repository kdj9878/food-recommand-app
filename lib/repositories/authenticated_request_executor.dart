import '../config/api_config.dart';
import 'api_client.dart';
import 'auth_session_store.dart';
import 'auth_token_refresh_service.dart';

class UnauthorizedRequestException implements Exception {
  const UnauthorizedRequestException();
}

class SessionRefreshException implements Exception {
  const SessionRefreshException();
}

class SessionExpiredException extends SessionRefreshException {
  const SessionExpiredException();
}

/// 인증 요청의 401 처리와 Refresh Token rotation을 한 곳에서 직렬화합니다.
class AuthenticatedRequestExecutor {
  AuthenticatedRequestExecutor({
    required AuthSessionStore sessionStore,
    ApiConfig apiConfig = const ApiConfig(),
    AuthTokenRefresher? tokenRefresher,
    ApiClient? apiClient,
  }) : _sessionStore = sessionStore,
       _tokenRefresher =
           tokenRefresher ??
           AuthTokenRefreshService(
             apiConfig: apiConfig,
             sessionStore: sessionStore,
             apiClient: apiClient,
           );

  final AuthSessionStore _sessionStore;
  final AuthTokenRefresher _tokenRefresher;

  Future<T> execute<T>(Future<T> Function(String accessToken) request) async {
    final attemptedToken = _accessToken();
    try {
      return await request(attemptedToken);
    } on UnauthorizedRequestException {
      // 다른 요청이 이미 토큰을 갱신했다면 중복 Refresh 없이 새 토큰으로 재시도
      final tokenWasAlreadyRefreshed =
          _sessionStore.accessToken != attemptedToken;
      if (!tokenWasAlreadyRefreshed && !await _tokenRefresher.refresh()) {
        throw const SessionRefreshException();
      }
    }

    try {
      // 인증 요청은 한 번만 재시도
      // 새 토큰도 거부되면 세션 전체를 무효화하고 로컬 인증 정보 정리
      return await request(_accessToken());
    } on UnauthorizedRequestException {
      await _sessionStore.clearSession();
      throw const SessionExpiredException();
    }
  }

  String _accessToken() {
    final token = _sessionStore.accessToken;
    if (token == null || token.isEmpty) throw const SessionRefreshException();
    return token;
  }
}
