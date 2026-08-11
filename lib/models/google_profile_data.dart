/// Google People API에서 가져온 선택 프로필 정보.
class GoogleProfileData {
  /// 성별 코드와 출생연도로 Google 프로필 정보 생성.
  const GoogleProfileData({this.gender, this.birthYear});

  /// People API 성별을 서버 프로필 형식으로 변환한 코드.
  final String? gender;

  /// Google 계정 생일에 연도가 공개된 경우의 출생연도.
  final int? birthYear;
}
