/// 상단 인증 영역에 표시할 사용자 상태 모델입니다.
class UserProfile {
  /// 사용자 로그인 상태, 이름, 프로필 이미지 URL을 만듭니다.
  const UserProfile({
    required this.isLoggedIn,
    this.name = '회원',
    this.profileImageUrl,
  });

  /// 로그인하지 않은 사용자 상태를 만듭니다.
  const UserProfile.guest()
      : isLoggedIn = false,
        name = '회원',
        profileImageUrl = null;

  /// 로그인한 사용자 상태를 만듭니다.
  const UserProfile.signedIn({
    this.name = '회원',
    this.profileImageUrl,
  }) : isLoggedIn = true;

  /// 로그인 여부입니다.
  final bool isLoggedIn;

  /// 프로필 메뉴에 표시할 회원 이름입니다.
  final String name;

  /// 사용자 프로필 이미지 URL입니다.
  ///
  /// 값이 없으면 기본 프로필 이미지가 표시됩니다.
  final String? profileImageUrl;
}
