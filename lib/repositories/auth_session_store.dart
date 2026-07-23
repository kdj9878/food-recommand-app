import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter/services.dart';
import 'dart:convert';
import 'dart:math';

/// 현재 앱의 서버 인증 토큰을 저장합니다.
abstract interface class AuthSessionStore {
  /// 현재 API 인증 토큰을 반환합니다.
  String? get accessToken;

  void saveAccessToken(String accessToken);

  /// 메모리에 저장된 Access Token만 삭제합니다.
  void clearAccessToken();

  Future<String?> readRefreshToken();
  Future<void> saveRefreshToken(String token);
  Future<void> deleteRefreshToken();
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  });
  Future<void> clearSession();
}

enum SessionStorageOperation { read, write, delete }

class SessionStorageException implements Exception {
  const SessionStorageException(this.operation, this.cause, this.stackTrace);

  final SessionStorageOperation operation;
  final Object cause;
  final StackTrace stackTrace;

  @override
  String toString() => 'SessionStorageException(operation: $operation)';
}

/// 인증 기기 ID를 보안 저장소에서 읽거나 저장하지 못한 오류입니다.
class DeviceIdStorageException extends SessionStorageException {
  const DeviceIdStorageException(
    super.operation,
    super.cause,
    super.stackTrace,
  );
}

/// 메모리에 현재 로그인 계정을 저장하는 세션 저장소입니다.
class MemoryAuthSessionStore implements AuthSessionStore {
  String? _accessToken;

  @override
  String? get accessToken => _accessToken;

  @override
  void saveAccessToken(String accessToken) {
    _accessToken = accessToken;
  }

  @override
  void clearAccessToken() {
    _accessToken = null;
  }

  String? _refreshToken;
  @override
  Future<String?> readRefreshToken() async => _refreshToken;
  @override
  Future<void> saveRefreshToken(String token) async {
    _refreshToken = token;
  }

  @override
  Future<void> deleteRefreshToken() async {
    _refreshToken = null;
  }

  @override
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  }) async {
    await saveRefreshToken(refreshToken);
    saveAccessToken(accessToken);
  }

  @override
  Future<void> clearSession() async {
    clearAccessToken();
    await deleteRefreshToken();
  }
}

/// Refresh Token은 OS 보안 저장소에, Access Token은 메모리에 보관합니다.
class SecureAuthSessionStore extends MemoryAuthSessionStore {
  SecureAuthSessionStore({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();
  static const _refreshTokenKey = 'auth.refresh_token';
  static const _sessionInvalidatedKey = 'auth.session_invalidated';
  static const _deviceIdKey = 'auth.device_id';
  final FlutterSecureStorage _storage;
  @override
  Future<String?> readRefreshToken() async {
    try {
      // 이전 세션 삭제가 일부만 성공했더라도 tombstone이 있으면
      // 남아 있는 Refresh Token을 복원에 사용하지 않음
      final invalidated = await _storage.read(key: _sessionInvalidatedKey);
      if (invalidated == 'true') return null;
      return await _storage.read(key: _refreshTokenKey);
    } on PlatformException catch (exception, stackTrace) {
      throw SessionStorageException(
        SessionStorageOperation.read,
        exception,
        stackTrace,
      );
    }
  }

  @override
  Future<void> saveRefreshToken(String token) async {
    try {
      await _storage.write(key: _refreshTokenKey, value: token);
    } on PlatformException catch (exception, stackTrace) {
      throw SessionStorageException(
        SessionStorageOperation.write,
        exception,
        stackTrace,
      );
    }
  }

  @override
  Future<void> deleteRefreshToken() async {
    try {
      await _storage.delete(key: _refreshTokenKey);
    } on PlatformException catch (exception, stackTrace) {
      throw SessionStorageException(
        SessionStorageOperation.delete,
        exception,
        stackTrace,
      );
    }
  }

  @override
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  }) async {
    try {
      await super.saveSession(
        accessToken: accessToken,
        refreshToken: refreshToken,
      );
      await _deleteInvalidatedMarker();
    } on SessionStorageException {
      await clearSession();
      rethrow;
    }
  }

  @override
  Future<void> clearSession() async {
    clearAccessToken();

    // 토큰보다 tombstone을 먼저 기록해 삭제 도중 앱이 종료되어도
    // 다음 실행에서 폐기된 세션의 자동 복원 차단
    SessionStorageException? failure;
    try {
      await _storage.write(key: _sessionInvalidatedKey, value: 'true');
    } on PlatformException catch (exception, stackTrace) {
      failure = SessionStorageException(
        SessionStorageOperation.write,
        exception,
        stackTrace,
      );
    }

    try {
      await deleteRefreshToken();
    } on SessionStorageException catch (exception) {
      failure ??= exception;
    }

    if (failure != null) {
      throw failure;
    }

    // Refresh Token 삭제까지 완료된 경우에만 tombstone 제거
    await _deleteInvalidatedMarker();
  }

  Future<void> _deleteInvalidatedMarker() async {
    try {
      await _storage.delete(key: _sessionInvalidatedKey);
    } on PlatformException catch (exception, stackTrace) {
      throw SessionStorageException(
        SessionStorageOperation.delete,
        exception,
        stackTrace,
      );
    }
  }

  Future<String> getOrCreateDeviceId() async {
    final String? existing;
    try {
      existing = await _storage.read(key: _deviceIdKey);
    } on PlatformException catch (exception, stackTrace) {
      throw DeviceIdStorageException(
        SessionStorageOperation.read,
        exception,
        stackTrace,
      );
    }
    if (existing != null && existing.isNotEmpty) {
      return existing;
    }

    final bytes = List<int>.generate(16, (_) => Random.secure().nextInt(256));
    final generated = base64UrlEncode(bytes).replaceAll('=', '');
    try {
      await _storage.write(key: _deviceIdKey, value: generated);
    } on PlatformException catch (exception, stackTrace) {
      throw DeviceIdStorageException(
        SessionStorageOperation.write,
        exception,
        stackTrace,
      );
    }
    return generated;
  }
}
