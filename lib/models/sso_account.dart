import 'auth_provider.dart';

/// SSO 인증 제공자에서 받은 계정 정보.
class SsoAccount {
  /// SSO 계정 정보를 생성
  const SsoAccount({
    required this.provider,
    required this.externalId,
    required this.email,
    required this.idToken,
    this.displayName,
  });

  /// 인증 제공자.
  final AuthProvider provider;

  /// 인증 제공자 내부 계정 ID.
  final String externalId;

  /// 계정 이메일.
  final String email;

  /// 서버 검증에 사용할 Google ID token.
  final String? idToken;

  /// 인증 제공자가 반환한 표시 이름.
  final String? displayName;
}
