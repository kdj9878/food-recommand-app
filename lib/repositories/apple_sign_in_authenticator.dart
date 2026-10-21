import 'dart:convert';

import 'package:crypto/crypto.dart';
import 'package:sign_in_with_apple/sign_in_with_apple.dart';

import '../models/auth_provider.dart';
import '../models/google_profile_data.dart';
import '../models/sso_account.dart';
import 'auth_repository.dart';
import 'sso_authenticator.dart';

/// Apple SDK credential 요청 함수.
typedef AppleCredentialRequester =
    Future<AuthorizationCredentialAppleID> Function(String hashedNonce);

/// Apple 로그인 지원 여부 조회 함수.
typedef AppleAvailabilityChecker = Future<bool> Function();

/// 인증 요청마다 사용할 원문 nonce 생성 함수.
typedef AppleRawNonceGenerator = String Function();

/// Sign in with Apple SDK 인증 결과를 서버 요청용 계정으로 변환.
class AppleSignInAuthenticator implements SsoAuthenticator {
  /// Apple 인증기를 생성.
  ///
  /// 테스트에서는 SDK 경계와 nonce 생성을 주입 가능.
  AppleSignInAuthenticator({
    AppleCredentialRequester? requestCredential,
    AppleAvailabilityChecker? checkAvailability,
    AppleRawNonceGenerator? generateRawNonce,
  }) : _requestCredential = requestCredential ?? _requestAppleCredential,
       _checkAvailability = checkAvailability ?? SignInWithApple.isAvailable,
       _generateRawNonce =
           generateRawNonce ?? (() => generateNonce(length: 32));

  final AppleCredentialRequester _requestCredential;
  final AppleAvailabilityChecker _checkAvailability;
  final AppleRawNonceGenerator _generateRawNonce;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    if (provider.id != AuthProvider.apple.id) {
      throw AuthException('${provider.label} 로그인은 아직 지원하지 않습니다.');
    }
    if (!await _checkAvailability()) {
      throw const AuthException('이 기기에서는 Apple 로그인을 사용할 수 없습니다.');
    }

    final rawNonce = _generateRawNonce();
    if (rawNonce.length < 32 || rawNonce.length > 128) {
      throw const AuthException('Apple 로그인 요청을 안전하게 생성하지 못했습니다.');
    }

    try {
      final credential = await _requestCredential(_hashNonce(rawNonce));
      final identityToken = credential.identityToken?.trim();
      final authorizationCode = credential.authorizationCode.trim();
      if (identityToken == null ||
          identityToken.isEmpty ||
          authorizationCode.isEmpty) {
        throw const AuthException('Apple 로그인 응답이 올바르지 않습니다. 다시 시도해 주세요.');
      }
      return SsoAccount(
        provider: provider,
        idToken: identityToken,
        authorizationCode: authorizationCode,
        rawNonce: rawNonce,
      );
    } on SignInWithAppleAuthorizationException catch (error) {
      if (error.code == AuthorizationErrorCode.canceled) {
        return null;
      }
      throw const AuthException('Apple 로그인에 실패했습니다. 다시 시도해 주세요.');
    } on SignInWithAppleException {
      throw const AuthException('Apple 로그인에 실패했습니다. 다시 시도해 주세요.');
    }
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() {
    throw const AuthException('Apple 계정에는 Google 프로필 동의를 적용할 수 없습니다.');
  }

  @override
  Future<void> signOut() async {
    // Apple SDK는 앱 로컬 세션을 유지하지 않으므로 별도 해제 작업 없음
  }

  static Future<AuthorizationCredentialAppleID> _requestAppleCredential(
    String hashedNonce,
  ) {
    return SignInWithApple.getAppleIDCredential(
      scopes: const [],
      nonce: hashedNonce,
    );
  }

  static String _hashNonce(String rawNonce) {
    final digest = sha256.convert(utf8.encode(rawNonce));
    return base64UrlEncode(digest.bytes).replaceAll('=', '');
  }
}
