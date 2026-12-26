import '../l10n/l10n.dart';

import '../models/auth_provider.dart';
import '../models/google_profile_data.dart';
import '../models/sso_account.dart';
import 'auth_repository.dart';
import 'sso_authenticator.dart';

/// 인증 제공자별 SDK 구현을 하나의 [SsoAuthenticator]로 연결.
class ProviderSsoAuthenticator implements SsoAuthenticator {
  /// Google과 Apple 인증기를 연결한 인증기 생성.
  ProviderSsoAuthenticator({
    required SsoAuthenticator googleAuthenticator,
    required SsoAuthenticator appleAuthenticator,
  }) : _googleAuthenticator = googleAuthenticator,
       _appleAuthenticator = appleAuthenticator;

  final SsoAuthenticator _googleAuthenticator;
  final SsoAuthenticator _appleAuthenticator;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) {
    return switch (provider.id) {
      'google' => _googleAuthenticator.authenticate(provider),
      'apple' => _appleAuthenticator.authenticate(provider),
      _ => throw AuthException(
        appL10n.providerNotSupported((provider.label).toString()),
      ),
    };
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() {
    return _googleAuthenticator.requestGoogleProfileData();
  }

  @override
  Future<void> signOut() async {
    await Future.wait([
      _googleAuthenticator.signOut(),
      _appleAuthenticator.signOut(),
    ]);
  }
}
