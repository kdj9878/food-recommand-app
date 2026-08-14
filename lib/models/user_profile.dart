/// 상단 인증 영역에 표시할 사용자 상태 모델.
class UserProfile {
  /// 사용자 로그인 상태와 이름을 생성
  const UserProfile({
    required this.isLoggedIn,
    this.name = '회원',
    this.gender,
    this.birthYear,
  });

  /// 로그인하지 않은 사용자 상태를 생성
  const UserProfile.guest()
    : isLoggedIn = false,
      name = '회원',
      gender = null,
      birthYear = null;

  /// 로그인한 사용자 상태를 생성
  const UserProfile.signedIn({this.name = '회원', this.gender, this.birthYear})
    : isLoggedIn = true;

  /// 로그인 여부.
  final bool isLoggedIn;

  /// 앱 메모리에서만 사용하는 프로필 메뉴 표시 이름
  final String name;

  /// 선택 입력 성별.
  final String? gender;

  /// 선택 입력 출생연도.
  final int? birthYear;
}
