import 'sso_account.dart';
import 'user_profile.dart';

/// SSO 로그인 이후 서버 회원 조회 결과.
class AuthSession {
  /// 인증 세션 조회 결과를 생성
  const AuthSession({
    required this.account,
    required this.isRegistered,
    this.accessToken,
    this.userProfile,
  });

  /// SSO 계정 정보.
  final SsoAccount account;

  /// 서버에 가입된 회원인지 여부.
  final bool isRegistered;

  /// 서버 API 호출에 사용할 access token.
  final String? accessToken;

  /// 가입된 회원일 때 사용할 프로필.
  final UserProfile? userProfile;
}
