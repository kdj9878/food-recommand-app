import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:google_sign_in/google_sign_in.dart';

import '../models/auth_provider.dart';
import '../models/google_profile_data.dart';
import '../models/sso_account.dart';
import 'auth_repository.dart';
import 'sso_authenticator.dart';

/// google_sign_in SDK로 Google 계정을 인증.
class GoogleSignInAuthenticator implements SsoAuthenticator {
  /// Google 인증기를 생성
  GoogleSignInAuthenticator({
    GoogleSignIn? googleSignIn,
    this.clientId = '',
    this.serverClientId = '',
  }) : _googleSignIn = googleSignIn ?? GoogleSignIn.instance;

  final GoogleSignIn _googleSignIn;

  /// Google OAuth 클라이언트 ID.
  final String clientId;

  /// 서버 검증용 OAuth 클라이언트 ID.
  final String serverClientId;

  bool _isInitialized = false;
  GoogleSignInAccount? _account;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    if (provider.id != AuthProvider.google.id) {
      throw AuthException('${provider.label} 로그인은 아직 지원하지 않습니다.');
    }

    await _initialize();
    if (!_googleSignIn.supportsAuthenticate()) {
      throw const AuthException('이 플랫폼에서는 Google 로그인 방식을 사용할 수 없습니다.');
    }

    try {
      final account = await _googleSignIn.authenticate();
      _account = account;
      return SsoAccount(
        provider: provider,
        externalId: account.id,
        email: account.email,
        displayName: account.displayName,
        idToken: account.authentication.idToken,
      );
    } on GoogleSignInException catch (error) {
      if (error.code == GoogleSignInExceptionCode.canceled) {
        return null;
      }
      throw AuthException(
        'Google 로그인에 실패했습니다. ${error.description ?? ''}'.trim(),
      );
    }
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() async {
    await _initialize();
    final account = _account ?? await _restoreGoogleAccount();
    if (account == null) {
      throw const AuthException('Google 계정 확인이 필요합니다. 다시 로그인한 뒤 시도해 주세요.');
    }
    _account = account;

    const scopes = [
      'https://www.googleapis.com/auth/user.birthday.read',
      'https://www.googleapis.com/auth/user.gender.read',
    ];
    try {
      final authorization = await account.authorizationClient.authorizeScopes(
        scopes,
      );
      return await _getGoogleProfileData(authorization.accessToken);
    } on GoogleSignInException catch (error) {
      if (error.code == GoogleSignInExceptionCode.canceled) {
        throw const AuthException('Google 프로필 정보 제공이 취소되었습니다.');
      }
      throw const AuthException('Google 프로필 정보 권한을 확인하지 못했습니다.');
    } on SocketException {
      throw const AuthException('Google 프로필 정보를 불러오지 못했습니다.');
    } on HttpException {
      throw const AuthException('Google 프로필 정보를 불러오지 못했습니다.');
    } on TimeoutException {
      throw const AuthException('Google 프로필 정보를 불러오지 못했습니다.');
    } on FormatException {
      throw const AuthException('Google 프로필 응답 형식이 올바르지 않습니다.');
    }
  }

  @override
  Future<void> signOut() async {
    await _initialize();
    await _googleSignIn.signOut();
    _account = null;
  }

  Future<GoogleSignInAccount?> _restoreGoogleAccount() async {
    final attempt = _googleSignIn.attemptLightweightAuthentication();
    return attempt == null ? null : await attempt;
  }

  Future<GoogleProfileData> _getGoogleProfileData(String accessToken) async {
    final client = HttpClient()..connectionTimeout = const Duration(seconds: 5);
    try {
      final uri = Uri.https('people.googleapis.com', '/v1/people/me', {
        'personFields': 'birthdays,genders',
        'sources': 'READ_SOURCE_TYPE_PROFILE',
      });
      final request = await client
          .getUrl(uri)
          .timeout(const Duration(seconds: 5));
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $accessToken',
      );
      final response = await request.close().timeout(
        const Duration(seconds: 5),
      );
      final body = await response
          .transform(utf8.decoder)
          .join()
          .timeout(const Duration(seconds: 5));
      if (response.statusCode < 200 || response.statusCode >= 300) {
        throw const AuthException('Google 프로필 정보를 불러오지 못했습니다.');
      }
      final json = jsonDecode(body);
      if (json is! Map<String, Object?>) {
        throw const FormatException();
      }
      return GoogleProfileData(
        gender: _genderFromJson(json['genders']),
        birthYear: _birthYearFromJson(json['birthdays']),
      );
    } finally {
      client.close(force: true);
    }
  }

  String? _genderFromJson(Object? value) {
    if (value is! List) {
      return null;
    }
    for (final item in value.whereType<Map>()) {
      switch (item['value']) {
        case 'male':
          return 'M';
        case 'female':
          return 'F';
      }
    }
    return null;
  }

  int? _birthYearFromJson(Object? value) {
    if (value is! List) {
      return null;
    }
    for (final item in value.whereType<Map>()) {
      final date = item['date'];
      final year = date is Map ? date['year'] : null;
      if (year is int && year > 0) {
        return year;
      }
    }
    return null;
  }

  Future<void> _initialize() async {
    if (_isInitialized) {
      return;
    }

    await _googleSignIn.initialize(
      clientId: clientId.isEmpty ? null : clientId,
      serverClientId: serverClientId.isEmpty ? null : serverClientId,
    );
    _isInitialized = true;
  }
}
