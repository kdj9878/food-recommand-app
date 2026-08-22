/// Google People API에서 가져온 선택 프로필 정보.
class GoogleProfileData {
  /// 성별 코드와 출생연도로 Google 프로필 정보 생성.
  const GoogleProfileData({this.gender, this.birthYear});

  /// People API [json] 응답에서 저장 가능한 성별 코드와 출생연도만 추출.
  factory GoogleProfileData.fromPeopleApiJson(Map<String, Object?> json) {
    return GoogleProfileData(
      gender: _genderFromJson(json['genders']),
      birthYear: _birthYearFromJson(json['birthdays']),
    );
  }

  /// People API 성별을 서버 프로필 형식으로 변환한 코드.
  final String? gender;

  /// Google 계정 생일에 연도가 공개된 경우의 출생연도.
  final int? birthYear;

  /// [value]의 첫 표준 성별 값을 서버 성별 코드로 변환.
  static String? _genderFromJson(Object? value) {
    if (value is! List) {
      return null;
    }
    for (final item in value.whereType<Map>()) {
      switch (item['value']) {
        case 'male':
          return 'M';
        case 'female':
          return 'F';
      }
    }
    return null;
  }

  /// [value]에서 공개된 첫 양수 출생연도를 추출.
  static int? _birthYearFromJson(Object? value) {
    if (value is! List) {
      return null;
    }
    for (final item in value.whereType<Map>()) {
      final date = item['date'];
      final year = date is Map ? date['year'] : null;
      if (year is int && year > 0) {
        return year;
      }
    }
    return null;
  }
}
