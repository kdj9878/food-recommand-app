import '../models/sso_account.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'dart:convert';
import 'dart:math';

/// 현재 앱 세션의 SSO 계정 정보를 저장합니다.
abstract interface class AuthSessionStore {
  /// 현재 로그인한 SSO 계정을 반환합니다.
  SsoAccount? get currentAccount;

  /// 현재 API 인증 토큰을 반환합니다.
  String? get accessToken;

  /// 현재 로그인한 SSO 계정을 저장합니다.
  void saveAccount(SsoAccount account);

  /// 현재 로그인한 SSO 계정과 API 인증 토큰을 저장합니다.
  void saveSession(SsoAccount account, String accessToken);

  /// 현재 로그인 세션 정보를 삭제합니다.
  void clear();

  Future<String?> readRefreshToken();
  Future<void> saveRefreshToken(String token);
  Future<void> deleteRefreshToken();
}

/// 메모리에 현재 로그인 계정을 저장하는 세션 저장소입니다.
class MemoryAuthSessionStore implements AuthSessionStore {
  SsoAccount? _currentAccount;
  String? _accessToken;

  @override
  SsoAccount? get currentAccount => _currentAccount;

  @override
  String? get accessToken => _accessToken;

  @override
  void saveAccount(SsoAccount account) {
    _currentAccount = account;
  }

  @override
  void saveSession(SsoAccount account, String accessToken) {
    _currentAccount = account;
    _accessToken = accessToken;
  }

  @override
  void clear() {
    _currentAccount = null;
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
    final existing = await _storage.read(key: _deviceIdKey);
    if (existing != null && existing.isNotEmpty) return existing;
    final bytes = List<int>.generate(16, (_) => Random.secure().nextInt(256));
    final generated = base64UrlEncode(bytes).replaceAll('=', '');
    await _storage.write(key: _deviceIdKey, value: generated);
    return generated;
  }
}
