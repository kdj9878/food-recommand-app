import 'auth_provider.dart';

/// SSO 인증 제공자에서 받은 계정 정보입니다.
class SsoAccount {
  /// SSO 계정 정보를 만듭니다.
  const SsoAccount({
    required this.provider,
    required this.externalId,
    required this.email,
    required this.idToken,
    this.displayName,
  });

  /// 인증 제공자입니다.
  final AuthProvider provider;

  /// 인증 제공자 내부 계정 ID입니다.
  final String externalId;

  /// 계정 이메일입니다.
  final String email;

  /// 서버 검증에 사용할 Google ID token입니다.
  final String? idToken;

  /// 인증 제공자가 반환한 표시 이름입니다.
  final String? displayName;
}
