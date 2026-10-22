import 'auth_provider.dart';

/// SSO 인증 제공자에서 받은 계정 정보.
class SsoAccount {
  /// SSO 계정 정보를 생성
  const SsoAccount({
    required this.provider,
    this.externalId,
    this.email,
    required this.idToken,
    this.authorizationCode,
    this.rawNonce,
    this.displayName,
  });

  /// 인증 제공자.
  final AuthProvider provider;

  /// 로그인 흐름 중에만 유지하는 인증 제공자 계정 ID
  final String? externalId;

  /// 로그인 흐름 중에만 유지하는 계정 이메일
  final String? email;

  /// 서버 검증에 사용할 SSO ID token.
  final String? idToken;

  /// Apple 서버 교환에 사용할 일회용 authorization code.
  final String? authorizationCode;

  /// Apple ID token nonce 검증에 사용할 해시 전 원문.
  final String? rawNonce;

  /// 로그인 흐름 중에만 유지하는 인증 제공자 표시 이름
  final String? displayName;
}
