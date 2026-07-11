import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter/services.dart';
import 'dart:convert';
import 'dart:math';

/// 현재 앱의 서버 인증 토큰을 저장합니다.
abstract interface class AuthSessionStore {
  /// 현재 API 인증 토큰을 반환합니다.
  String? get accessToken;

  void saveAccessToken(String accessToken);

  /// 현재 로그인 세션 정보를 삭제합니다.
  void clear();

  Future<String?> readRefreshToken();
  Future<void> saveRefreshToken(String token);
  Future<void> deleteRefreshToken();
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
  void clear() {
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
}

/// Refresh Token은 OS 보안 저장소에, Access Token은 메모리에 보관합니다.
class SecureAuthSessionStore extends MemoryAuthSessionStore {
  SecureAuthSessionStore({FlutterSecureStorage? storage})
    : _storage = storage ?? const FlutterSecureStorage();
  static const _refreshTokenKey = 'auth.refresh_token';
  static const _deviceIdKey = 'auth.device_id';
  final FlutterSecureStorage _storage;
  @override
  Future<String?> readRefreshToken() => _storage.read(key: _refreshTokenKey);
  @override
  Future<void> saveRefreshToken(String token) =>
      _storage.write(key: _refreshTokenKey, value: token);
  @override
  Future<void> deleteRefreshToken() => _storage.delete(key: _refreshTokenKey);

  Future<String> getOrCreateDeviceId() async {
    final bytes = List<int>.generate(16, (_) => Random.secure().nextInt(256));
    final generated = base64UrlEncode(bytes).replaceAll('=', '');
    try {
      final existing = await _storage.read(key: _deviceIdKey);
      if (existing != null && existing.isNotEmpty) return existing;
      await _storage.write(key: _deviceIdKey, value: generated);
    } on PlatformException {
      return generated;
    }
    return generated;
  }
}
