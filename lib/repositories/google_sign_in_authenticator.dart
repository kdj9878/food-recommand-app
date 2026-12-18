import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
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

  /// iOS Google OAuth 클라이언트 ID. Android에서는 패키지·서명 인증서로 식별
  final String clientId;

  /// 서버 검증용 OAuth 클라이언트 ID.
  final String serverClientId;

  bool _isInitialized = false;
  GoogleSignInAccount? _account;

  /// [provider]의 Google 인증 결과를 SSO 계정으로 변환
  ///
  /// 사용자 취소 시 `null`, SDK 초기화·로그인 실패 시 상세 원문을 제외한
  /// 사용자 안내 메시지의 [AuthException] 발생
  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    if (provider.id != AuthProvider.google.id) {
      throw AuthException('${provider.label} 로그인은 아직 지원하지 않습니다.');
    }

    try {
      await _initialize();
      if (!_googleSignIn.supportsAuthenticate()) {
        throw const AuthException('이 기기에서는 Google 로그인을 사용할 수 없어요.');
      }
      final account = await _googleSignIn.authenticate();
      _account = account;
      return SsoAccount(
        provider: provider,
        externalId: account.id,
        email: account.email,
        idToken: account.authentication.idToken,
        displayName: account.displayName,
      );
    } on GoogleSignInException catch (error) {
      if (error.code == GoogleSignInExceptionCode.canceled) {
        return null;
      }
      throw const AuthException('Google 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.');
    }
  }

  /// 추가 프로필 범위 승인 후 People API의 성별·출생연도 조회.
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
      throw const AuthException('Google 프로필 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
    }
  }

  /// Google 세션과 메모리에 보관한 현재 계정 해제.
  @override
  Future<void> signOut() async {
    await _initialize();
    await _googleSignIn.signOut();
    _account = null;
  }

  /// 기존 Google 계정의 경량 인증 복원 결과.
  Future<GoogleSignInAccount?> _restoreGoogleAccount() async {
    final attempt = _googleSignIn.attemptLightweightAuthentication();
    return attempt == null ? null : await attempt;
  }

  /// [accessToken]으로 People API 프로필을 조회해 허용 값만 변환.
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
      return GoogleProfileData.fromPeopleApiJson(json);
    } finally {
      client.close(force: true);
    }
  }

  /// Google Sign-In SDK의 최초 한 번 초기화.
  Future<void> _initialize() async {
    if (_isInitialized) {
      return;
    }

    await _googleSignIn.initialize(
      clientId:
          defaultTargetPlatform == TargetPlatform.iOS && clientId.isNotEmpty
          ? clientId
          : null,
      serverClientId: serverClientId.isEmpty ? null : serverClientId,
    );
    _isInitialized = true;
  }
}
