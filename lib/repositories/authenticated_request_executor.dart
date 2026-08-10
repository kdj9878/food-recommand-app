import '../config/api_config.dart';
import 'api_client.dart';
import 'auth_session_store.dart';
import 'auth_token_refresh_service.dart';

/// API가 인증 토큰을 거부했음을 공통 실행 계층에 전달하는 예외
class UnauthorizedRequestException implements Exception {
  /// 인증 거부를 나타내는 예외 생성
  const UnauthorizedRequestException();
}

/// 인증 토큰 갱신 또는 조회가 불가능한 예외
class SessionRefreshException implements Exception {
  /// 인증 세션 갱신 실패를 나타내는 예외 생성
  const SessionRefreshException();
}

/// 갱신 후 재시도까지 거부되어 세션이 만료된 예외
class SessionExpiredException extends SessionRefreshException {
  /// 재시도 후에도 인증이 거부된 세션 만료 예외 생성
  const SessionExpiredException();
}

/// 인증 요청의 401 처리와 Refresh Token rotation을 한 곳에서 직렬화.
class AuthenticatedRequestExecutor {
  /// [sessionStore]와 토큰 갱신기를 사용하는 인증 요청 실행기 생성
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

  /// 현재 access token을 전달해 [request]를 실행하고 그 결과를 반환.
  ///
  /// 다른 동시 요청이 이미 토큰을 바꿨다면 Refresh API를 다시 호출하지 않음
  /// 갱신된 토큰도 거부되면 로컬 세션을 삭제하고 [SessionExpiredException]을
  /// 던짐 토큰을 읽거나 갱신할 수 없으면 [SessionRefreshException]을 던짐
  Future<T> execute<T>(Future<T> Function(String accessToken) request) async {
    final attemptedToken = _accessToken();
    try {
      return await request(attemptedToken);
    } on UnauthorizedRequestException {
      // 동시 요청이 이미 갱신했다면 현재 요청은 새 토큰으로만 재시도
      final tokenWasAlreadyRefreshed =
          _sessionStore.accessToken != attemptedToken;
      if (!tokenWasAlreadyRefreshed && !await _tokenRefresher.refresh()) {
        throw const SessionRefreshException();
      }
    }

    try {
      // 무한 401 반복을 막기 위해 갱신 후 요청은 정확히 한 번만 실행
      return await request(_accessToken());
    } on UnauthorizedRequestException {
      // 새 토큰까지 거부되면 복구 불가능한 세션으로 판단해 자동 복원 차단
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
