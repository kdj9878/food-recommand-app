import '../l10n/l10n.dart';

import 'dart:convert';
import 'dart:developer' as developer;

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

/// 토큰 값을 제외한 Apple 인증 상태 기록 함수.
typedef AppleAuthDiagnosticLogger = void Function(String event);

/// Sign in with Apple SDK 인증 결과를 서버 요청용 계정으로 변환.
class AppleSignInAuthenticator implements SsoAuthenticator {
  /// Apple 인증기를 생성.
  ///
  /// 테스트에서는 SDK 경계와 nonce 생성을 주입 가능.
  AppleSignInAuthenticator({
    AppleCredentialRequester? requestCredential,
    AppleAvailabilityChecker? checkAvailability,
    AppleRawNonceGenerator? generateRawNonce,
    AppleAuthDiagnosticLogger? logDiagnostic,
  }) : _requestCredential = requestCredential ?? _requestAppleCredential,
       _checkAvailability = checkAvailability ?? SignInWithApple.isAvailable,
       _generateRawNonce =
           generateRawNonce ?? (() => generateNonce(length: 32)),
       _logDiagnostic = logDiagnostic ?? _defaultLogDiagnostic;

  final AppleCredentialRequester _requestCredential;
  final AppleAvailabilityChecker _checkAvailability;
  final AppleRawNonceGenerator _generateRawNonce;
  final AppleAuthDiagnosticLogger _logDiagnostic;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    if (provider.id != AuthProvider.apple.id) {
      throw AuthException(
        appL10n.providerNotSupported((provider.label).toString()),
      );
    }
    if (!await _checkAvailability()) {
      throw AuthException(appL10n.appleUnavailable);
    }

    final rawNonce = _generateRawNonce();
    if (rawNonce.length < 32 || rawNonce.length > 128) {
      throw AuthException(appL10n.appleLoginRetry);
    }

    try {
      final credential = await _requestCredential(_hashNonce(rawNonce));
      final identityToken = credential.identityToken?.trim();
      final authorizationCode = credential.authorizationCode.trim();
      if (identityToken == null ||
          identityToken.isEmpty ||
          authorizationCode.isEmpty) {
        throw AuthException(appL10n.appleLoginRetry);
      }
      return SsoAccount(
        provider: provider,
        idToken: identityToken,
        authorizationCode: authorizationCode,
        rawNonce: rawNonce,
      );
    } on SignInWithAppleAuthorizationException catch (error) {
      if (error.code == AuthorizationErrorCode.canceled) {
        _logDiagnostic('authorization_canceled');
        return null;
      }
      _logDiagnostic('authorization_failed:${error.code.name}');
      throw AuthException(_messageForAuthorizationError(error.code));
    } on SignInWithAppleException catch (error) {
      _logDiagnostic('sdk_failed:${error.runtimeType}');
      throw AuthException(appL10n.appleLoginFailed);
    }
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() {
    throw AuthException(appL10n.appleGoogleConsentUnsupported);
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

  static String _messageForAuthorizationError(AuthorizationErrorCode code) {
    return switch (code) {
      AuthorizationErrorCode.failed => appL10n.appleAuthenticationFailed,
      AuthorizationErrorCode.invalidResponse => appL10n.appleResponseFailed,
      AuthorizationErrorCode.notHandled ||
      AuthorizationErrorCode.notInteractive => appL10n.appleRequestFailed,
      _ => appL10n.appleLoginFailed,
    };
  }

  static void _defaultLogDiagnostic(String event) {
    developer.log(event, name: 'auth.apple');
  }
}
