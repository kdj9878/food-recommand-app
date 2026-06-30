/// 회원 프로필 변경 요청입니다.
class UpdateUserProfile {
  /// 변경할 회원 프로필을 만듭니다.
  const UpdateUserProfile({required this.name, this.gender, this.birthYear});

  /// 회원 이름입니다.
  final String name;

  /// 선택 입력 성별 코드입니다.
  final String? gender;

  /// 선택 입력 출생연도입니다.
  final int? birthYear;
}
