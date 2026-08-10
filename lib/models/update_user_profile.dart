/// 회원 프로필 변경 요청.
class UpdateUserProfile {
  /// 변경할 회원 프로필을 생성
  const UpdateUserProfile({required this.name, this.gender, this.birthYear});

  /// 회원 이름.
  final String name;

  /// 선택 입력 성별 코드.
  final String? gender;

  /// 선택 입력 출생연도.
  final int? birthYear;
}
