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
      final tokenWasAlreadyRefreshed =
          _sessionStore.accessToken != attemptedToken;
      if (!tokenWasAlreadyRefreshed && !await _tokenRefresher.refresh()) {
        throw const SessionRefreshException();
      }
    }

    try {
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
