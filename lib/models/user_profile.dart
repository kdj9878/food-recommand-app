/// 상단 인증 영역에 표시할 사용자 상태 모델입니다.
class UserProfile {
  /// 사용자 로그인 상태와 이름을 만듭니다.
  const UserProfile({
    required this.isLoggedIn,
    this.name = '회원',
    this.gender,
    this.birthYear,
  });

  /// 로그인하지 않은 사용자 상태를 만듭니다.
  const UserProfile.guest()
    : isLoggedIn = false,
      name = '회원',
      gender = null,
      birthYear = null;

  /// 로그인한 사용자 상태를 만듭니다.
  const UserProfile.signedIn({this.name = '회원', this.gender, this.birthYear})
    : isLoggedIn = true;

  /// 로그인 여부입니다.
  final bool isLoggedIn;

  /// 프로필 메뉴에 표시할 회원 이름입니다.
  final String name;

  /// 선택 입력 성별입니다.
  final String? gender;

  /// 선택 입력 출생연도입니다.
  final int? birthYear;
}
