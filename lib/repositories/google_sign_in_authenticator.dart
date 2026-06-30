import 'package:google_sign_in/google_sign_in.dart';

import '../models/auth_provider.dart';
import '../models/sso_account.dart';
import 'auth_repository.dart';
import 'sso_authenticator.dart';

/// google_sign_in SDK로 Google 계정을 인증합니다.
class GoogleSignInAuthenticator implements SsoAuthenticator {
  /// Google 인증기를 만듭니다.
  GoogleSignInAuthenticator({
    GoogleSignIn? googleSignIn,
    this.clientId = '',
    this.serverClientId = '',
  }) : _googleSignIn = googleSignIn ?? GoogleSignIn.instance;

  final GoogleSignIn _googleSignIn;

  /// Google OAuth 클라이언트 ID입니다.
  final String clientId;

  /// 서버 검증용 OAuth 클라이언트 ID입니다.
  final String serverClientId;

  bool _isInitialized = false;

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
  Future<void> signOut() async {
    await _initialize();
    await _googleSignIn.signOut();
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
