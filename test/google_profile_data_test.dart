import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';

/// People API 성별·생일 fixture 변환 회귀 테스트.
void main() {
  group('People API 성별 응답', () {
    test('male과 female만 서버 성별 코드로 변환', () {
      const maleFixture = <String, Object?>{
        'genders': [
          <String, Object?>{'value': 'male'},
        ],
      };
      const femaleFixture = <String, Object?>{
        'genders': [
          <String, Object?>{'value': 'female'},
        ],
      };

      expect(GoogleProfileData.fromPeopleApiJson(maleFixture).gender, 'M');
      expect(GoogleProfileData.fromPeopleApiJson(femaleFixture).gender, 'F');
    });

    test('미설정과 사용자 정의 값은 저장하지 않음', () {
      const unspecifiedFixture = <String, Object?>{
        'genders': [
          <String, Object?>{'value': 'unspecified'},
        ],
      };
      const customFixture = <String, Object?>{
        'genders': [
          <String, Object?>{'value': 'custom-gender'},
        ],
      };

      expect(
        GoogleProfileData.fromPeopleApiJson(unspecifiedFixture).gender,
        isNull,
      );
      expect(GoogleProfileData.fromPeopleApiJson(customFixture).gender, isNull);
      expect(GoogleProfileData.fromPeopleApiJson(const {}).gender, isNull);
    });
  });

  group('People API 생일 응답', () {
    test('공개된 출생연도만 변환', () {
      const fixture = <String, Object?>{
        'birthdays': [
          <String, Object?>{
            'date': <String, Object?>{'year': 1995, 'month': 8, 'day': 11},
          },
        ],
      };

      expect(GoogleProfileData.fromPeopleApiJson(fixture).birthYear, 1995);
    });

    test('연도 누락과 0은 저장하지 않음', () {
      const missingYearFixture = <String, Object?>{
        'birthdays': [
          <String, Object?>{
            'date': <String, Object?>{'month': 8, 'day': 11},
          },
        ],
      };
      const zeroYearFixture = <String, Object?>{
        'birthdays': [
          <String, Object?>{
            'date': <String, Object?>{'year': 0, 'month': 8, 'day': 11},
          },
        ],
      };

      expect(
        GoogleProfileData.fromPeopleApiJson(missingYearFixture).birthYear,
        isNull,
      );
      expect(
        GoogleProfileData.fromPeopleApiJson(zeroYearFixture).birthYear,
        isNull,
      );
      expect(GoogleProfileData.fromPeopleApiJson(const {}).birthYear, isNull);
    });
  });
}
