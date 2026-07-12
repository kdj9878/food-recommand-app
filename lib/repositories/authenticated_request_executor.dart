import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';

import '../config/api_config.dart';
import 'auth_session_store.dart';

class UnauthorizedRequestException implements Exception {
  const UnauthorizedRequestException();
}

class SessionRefreshException implements Exception {
  const SessionRefreshException();
}

/// 인증 요청의 401 처리와 Refresh Token rotation을 한 곳에서 직렬화합니다.
class AuthenticatedRequestExecutor {
  AuthenticatedRequestExecutor({
    required ApiConfig apiConfig,
    required AuthSessionStore sessionStore,
  }) : _apiConfig = apiConfig,
       _sessionStore = sessionStore;

  static const _timeout = Duration(seconds: 5);
  final ApiConfig _apiConfig;
  final AuthSessionStore _sessionStore;
  Future<bool>? _refreshInFlight;

  Future<T> execute<T>(Future<T> Function(String accessToken) request) async {
    final attemptedToken = _accessToken();
    try {
      return await request(attemptedToken);
    } on UnauthorizedRequestException {
      final tokenWasAlreadyRefreshed =
          _sessionStore.accessToken != attemptedToken;
      if (!tokenWasAlreadyRefreshed && !await _refreshOnce()) {
        throw const SessionRefreshException();
      }
    }

    try {
      return await request(_accessToken());
    } on UnauthorizedRequestException {
      await _clearSessionSafely();
      throw const SessionRefreshException();
    }
  }

  Future<bool> _refreshOnce() {
    final existing = _refreshInFlight;
    if (existing != null) return existing;
    final refresh = _refreshTokens();
    _refreshInFlight = refresh;
    return refresh.whenComplete(() => _refreshInFlight = null);
  }

  Future<bool> _refreshTokens() async {
    try {
      final refreshToken = await _sessionStore.readRefreshToken();
      if (refreshToken == null || refreshToken.isEmpty) {
        return _clearFailedSession();
      }
      final client = HttpClient()..connectionTimeout = _timeout;
      try {
        final request = await client
            .postUrl(
              Uri.parse('${_apiConfig.baseUrl}/api/auth/sso/token/refresh'),
            )
            .timeout(_timeout);
        request.headers.contentType = ContentType.json;
        request.write(jsonEncode({'refreshToken': refreshToken}));
        final response = await request.close().timeout(_timeout);
        final body = await response
            .transform(utf8.decoder)
            .join()
            .timeout(_timeout);
        if (response.statusCode < 200 || response.statusCode >= 300) {
          return _clearFailedSession();
        }
        final decoded = jsonDecode(body);
        if (decoded is! Map<String, Object?>) {
          return _clearFailedSession();
        }
        final accessToken = decoded['accessToken'];
        final rotatedRefreshToken = decoded['refreshToken'];
        if (accessToken is! String ||
            accessToken.isEmpty ||
            rotatedRefreshToken is! String ||
            rotatedRefreshToken.isEmpty) {
          return _clearFailedSession();
        }
        _sessionStore.saveAccessToken(accessToken);
        await _sessionStore.saveRefreshToken(rotatedRefreshToken);
        return true;
      } finally {
        client.close(force: true);
      }
    } on Object {
      await _clearSessionSafely();
      return false;
    }
  }

  Future<bool> _clearFailedSession() async {
    await _clearSessionSafely();
    return false;
  }

  String _accessToken() {
    final token = _sessionStore.accessToken;
    if (token == null || token.isEmpty) throw const SessionRefreshException();
    return token;
  }

  Future<void> _clearSessionSafely() async {
    _sessionStore.clear();
    try {
      await _sessionStore.deleteRefreshToken();
    } on PlatformException {
      // 메모리 세션은 이미 제거됐습니다.
    }
  }
}
