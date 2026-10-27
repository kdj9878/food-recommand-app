import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/ad_unit_ids.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/app_env.dart';

void main() {
  const banner = 'ca-app-pub-0000000000000000/0000000001';
  const interstitial = 'ca-app-pub-0000000000000000/0000000002';

  test('운영 설정의 배너와 전면 광고 단위를 서로 바꾸지 않고 적용', () {
    final units = IosProductionAdUnits.fromEnv(
      const AppEnv({
        'ADMOB_IOS_BANNER_ID': banner,
        'ADMOB_IOS_INTERSTITIAL_ID': interstitial,
      }),
    );
    expect(units.banner, banner);
    expect(units.interstitial, interstitial);
  });

  for (final values in <Map<String, String>>[
    {},
    {'ADMOB_IOS_BANNER_ID': banner},
    {'ADMOB_IOS_INTERSTITIAL_ID': interstitial},
    {
      'ADMOB_IOS_BANNER_ID': 'invalid',
      'ADMOB_IOS_INTERSTITIAL_ID': interstitial,
    },
    {'ADMOB_IOS_BANNER_ID': banner, 'ADMOB_IOS_INTERSTITIAL_ID': 'invalid'},
    {'ADMOB_IOS_BANNER_ID': banner, 'ADMOB_IOS_INTERSTITIAL_ID': banner},
    {
      'ADMOB_IOS_BANNER_ID': banner,
      'ADMOB_IOS_INTERSTITIAL_ID': 'ca-app-pub-1111111111111111/0000000002',
    },
  ]) {
    test('누락·잘못된 형식·동일 단위·게시자 불일치 거부: $values', () {
      expect(
        () => IosProductionAdUnits.fromEnv(AppEnv(values)),
        throwsA(isA<AppConfigurationException>()),
      );
    });
  }

  test('테스트 빌드는 운영 설정 없이도 Google 테스트 광고 사용', () {
    AdUnitIds.configure(const AppEnv({}));
    expect(AdUnitIds.detailBanner, startsWith('ca-app-pub-3940256099942544/'));
    expect(
      AdUnitIds.recommendationResetInterstitial,
      startsWith('ca-app-pub-3940256099942544/'),
    );
  });
}
