import 'sso_account.dart';

/// SSO 회원가입 시 서버에 전달할 프로필.
class SignUpProfile {
  /// 회원가입 프로필을 생성
  const SignUpProfile({
    required this.account,
    required this.name,
    this.gender,
    this.birthYear,
  });

  /// 가입할 SSO 계정.
  final SsoAccount account;

  /// 회원 이름.
  final String name;

  /// 선택 입력 성별.
  final String? gender;

  /// 선택 입력 출생연도.
  final int? birthYear;
}
