import 'sso_account.dart';

/// SSO 회원가입 시 서버에 전달할 프로필입니다.
class SignUpProfile {
  /// 회원가입 프로필을 만듭니다.
  const SignUpProfile({
    required this.account,
    required this.name,
    this.gender,
    this.birthYear,
  });

  /// 가입할 SSO 계정입니다.
  final SsoAccount account;

  /// 회원 이름입니다.
  final String name;

  /// 선택 입력 성별입니다.
  final String? gender;

  /// 선택 입력 출생연도입니다.
  final int? birthYear;
}
