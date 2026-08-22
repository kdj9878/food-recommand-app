import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter/services.dart';
import 'dart:convert';
import 'dart:math';

/// 현재 앱의 서버 인증 토큰을 저장.
abstract interface class AuthSessionStore {
  /// 현재 API 인증 토큰을 반환.
  String? get accessToken;

  /// API 요청에 사용할 Access Token을 메모리에 저장
  void saveAccessToken(String accessToken);

  /// 메모리에 저장된 Access Token만 삭제.
  void clearAccessToken();

  /// 저장된 Refresh Token을 반환
  Future<String?> readRefreshToken();

  /// Refresh Token을 저장
  Future<void> saveRefreshToken(String token);

  /// 저장된 Refresh Token을 삭제
  Future<void> deleteRefreshToken();

  /// Access Token과 Refresh Token을 하나의 로그인 세션으로 저장
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  });

  /// Access Token과 Refresh Token을 모두 삭제
  Future<void> clearSession();

  /// 기존 앱 설치 기기 ID를 반환하거나 새 값을 생성
  Future<String> getOrCreateDeviceId();

  /// 기존 앱 설치 기기 ID를 삭제하고 새 값을 생성해 반환
  Future<String> resetDeviceId();
}

/// 인증 저장소에서 실패한 작업 종류
enum SessionStorageOperation {
  /// 저장 값 읽기
  read,

  /// 저장 값 쓰기
  write,

  /// 저장 값 삭제
  delete,
}

/// 인증 저장소 작업이 실패했을 때 원인을 보존하는 예외
class SessionStorageException implements Exception {
  /// 실패한 [operation]과 원본 [cause], [stackTrace]를 보존하는 예외 생성
  const SessionStorageException(this.operation, this.cause, this.stackTrace);

  /// 실패한 저장소 작업
  final SessionStorageOperation operation;

  /// 저장소가 반환한 원본 예외
  final Object cause;

  /// 원본 예외가 발생한 스택
  final StackTrace stackTrace;

  @override
  String toString() => 'SessionStorageException(operation: $operation)';
}

/// 인증 기기 ID를 보안 저장소에서 읽거나 저장하지 못한 오류.
class DeviceIdStorageException extends SessionStorageException {
  /// 기기 ID 저장 작업의 실패 정보를 보존하는 예외 생성
  const DeviceIdStorageException(
    super.operation,
    super.cause,
    super.stackTrace,
  );
}

/// 메모리에 현재 로그인 계정을 저장하는 세션 저장소.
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
  String? _deviceId;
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

  /// 기존 인증 기기 ID를 반환하거나 안전한 난수 ID를 생성
  @override
  Future<String> getOrCreateDeviceId() async {
    return _deviceId ??= _generateDeviceId();
  }

  @override
  Future<String> resetDeviceId() async {
    _deviceId = _generateDeviceId();
    return _deviceId!;
  }
}

/// OS 저장소에 노출할 원본 정보를 포함하지 않는 난수 기기 ID 생성
String _generateDeviceId() {
  final bytes = List<int>.generate(16, (_) => Random.secure().nextInt(256));
  return base64UrlEncode(bytes).replaceAll('=', '');
}

/// Refresh Token은 OS 보안 저장소에, Access Token은 메모리에 보관.
class SecureAuthSessionStore extends MemoryAuthSessionStore {
  /// 선택적인 [storage]를 사용하는 보안 인증 세션 저장소 생성
  SecureAuthSessionStore({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();
  static const _refreshTokenKey = 'auth.refresh_token';
  static const _sessionInvalidatedKey = 'auth.session_invalidated';
  static const _deviceIdKey = 'auth.device_id';
  final FlutterSecureStorage _storage;
  @override
  /// 보안 저장소에서 유효한 Refresh Token을 읽음
  ///
  /// 세션 무효화 마커가 남아 있으면 이전 삭제가 중단된 것으로 판단해 토큰이
  /// 실제로 남아 있어도 반환하지 않음
  Future<String?> readRefreshToken() async {
    try {
      // 삭제 도중 앱이 종료된 세션의 잔여 Refresh Token 재사용 차단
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
  /// 메모리 Access Token과 보안 저장소 Refresh Token을 모두 삭제
  ///
  /// 삭제 전에 무효화 마커를 기록해 작업 중 앱이 종료돼도 다음 실행에서
  /// 폐기된 세션을 자동 복원하지 못하게 함 모든 삭제가 성공한 뒤에만
  /// 마커를 제거함
  Future<void> clearSession() async {
    clearAccessToken();

    // 토큰 삭제보다 무효화 마커를 먼저 기록해 작업 순서를 장애 안전하게 유지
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
      // 마커를 남긴 채 실패를 전달해 다음 실행에서도 세션 복원은 차단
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

  /// 기존 인증 기기 ID를 반환하거나 안전한 난수 ID를 생성해 저장
  ///
  /// 앱 설치 단위 인증 세션을 구분하는 값이며 저장 실패 시 매 실행마다 다른
  /// ID로 인증 요청을 보내지 않도록 [DeviceIdStorageException]을 발생시킴
  @override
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

    final generated = _generateDeviceId();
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

  @override
  /// 기존 인증 기기 ID를 삭제하고 새 설치 식별자를 저장해 반환
  ///
  /// 삭제 또는 저장 실패 시 이전 값을 계속 사용하지 않도록
  /// [DeviceIdStorageException]을 발생시킴
  Future<String> resetDeviceId() async {
    try {
      await _storage.delete(key: _deviceIdKey);
    } on PlatformException catch (exception, stackTrace) {
      throw DeviceIdStorageException(
        SessionStorageOperation.delete,
        exception,
        stackTrace,
      );
    }
    return getOrCreateDeviceId();
  }
}
