import '../models/auth_provider.dart';
import '../models/sso_account.dart';

/// SSO provider SDK 인증을 수행합니다.
abstract interface class SsoAuthenticator {
  /// provider 인증을 수행하고 계정 정보를 반환합니다.
  Future<SsoAccount?> authenticate(AuthProvider provider);

  /// SDK의 현재 인증 상태를 해제합니다.
  Future<void> signOut();
}
