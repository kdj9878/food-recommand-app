import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/ad_unit_ids.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/app_env.dart';

void main() {
  const banner = 'ca-app-pub-0000000000000000/0000000001';
  const interstitial = 'ca-app-pub-0000000000000000/0000000002';

  test('운영 설정의 배너와 전면 광고 단위를 서로 바꾸지 않고 적용', () {
    final units = ProductionAdUnits.fromEnv(
      const AppEnv({
        'ADMOB_IOS_BANNER_ID': banner,
        'ADMOB_IOS_INTERSTITIAL_ID': interstitial,
      }),
      platform: TargetPlatform.iOS,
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
        () => ProductionAdUnits.fromEnv(
          AppEnv(values),
          platform: TargetPlatform.iOS,
        ),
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

  const app = 'ca-app-pub-0000000000000000~0000000003';
  const androidValues = {
    'ADMOB_ANDROID_APP_ID': app,
    'ADMOB_ANDROID_BANNER_ID': banner,
    'ADMOB_ANDROID_INTERSTITIAL_ID': interstitial,
  };

  test('Android Release는 같은 게시자의 운영 앱·배너·전면 광고 선택', () {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    addTearDown(() {
      AdUnitIds.configure(const AppEnv({}));
      debugDefaultTargetPlatformOverride = null;
    });
    AdUnitIds.configure(const AppEnv(androidValues), releaseMode: true);
    const developmentTest = bool.fromEnvironment('ENABLE_CRASHLYTICS_TEST');
    expect(
      AdUnitIds.detailBanner,
      developmentTest ? 'ca-app-pub-3940256099942544/6300978111' : banner,
    );
    expect(
      AdUnitIds.recommendationResetInterstitial,
      developmentTest ? 'ca-app-pub-3940256099942544/1033173712' : interstitial,
    );
    AdUnitIds.configure(const AppEnv({}));
    expect(AdUnitIds.detailBanner, 'ca-app-pub-3940256099942544/6300978111');
    expect(
      AdUnitIds.recommendationResetInterstitial,
      'ca-app-pub-3940256099942544/1033173712',
    );
  });

  test('iOS 운영 광고 선택과 개발 테스트 광고 유지', () {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    addTearDown(() {
      AdUnitIds.configure(const AppEnv({}));
      debugDefaultTargetPlatformOverride = null;
    });
    AdUnitIds.configure(
      const AppEnv({
        'ADMOB_IOS_BANNER_ID': banner,
        'ADMOB_IOS_INTERSTITIAL_ID': interstitial,
      }),
      releaseMode: true,
    );
    expect(AdUnitIds.detailBanner, banner);
    expect(AdUnitIds.recommendationResetInterstitial, interstitial);
    AdUnitIds.configure(const AppEnv({}));
    expect(AdUnitIds.detailBanner, 'ca-app-pub-3940256099942544/2934735716');
    expect(
      AdUnitIds.recommendationResetInterstitial,
      'ca-app-pub-3940256099942544/4411468910',
    );
  });

  for (final replacement in <Map<String, String>>[
    {'ADMOB_ANDROID_APP_ID': ''},
    {'ADMOB_ANDROID_APP_ID': 'invalid'},
    {'ADMOB_ANDROID_APP_ID': banner},
    {'ADMOB_ANDROID_APP_ID': 'ca-app-pub-1111111111111111~0000000003'},
    {'ADMOB_ANDROID_BANNER_ID': ''},
    {'ADMOB_ANDROID_BANNER_ID': 'invalid'},
    {'ADMOB_ANDROID_INTERSTITIAL_ID': ''},
    {'ADMOB_ANDROID_INTERSTITIAL_ID': 'invalid'},
    {'ADMOB_ANDROID_INTERSTITIAL_ID': banner},
    {'ADMOB_ANDROID_INTERSTITIAL_ID': 'ca-app-pub-1111111111111111/0000000002'},
    {
      'ADMOB_ANDROID_APP_ID': 'ca-app-pub-3940256099942544~3347511713',
      'ADMOB_ANDROID_BANNER_ID': 'ca-app-pub-3940256099942544/6300978111',
      'ADMOB_ANDROID_INTERSTITIAL_ID': 'ca-app-pub-3940256099942544/1033173712',
    },
  ]) {
    test('Android 운영 설정 누락·혼용·테스트 광고 거부: $replacement', () {
      expect(
        () => ProductionAdUnits.fromEnv(
          AppEnv({...androidValues, ...replacement}),
          platform: TargetPlatform.android,
        ),
        throwsA(isA<AppConfigurationException>()),
      );
    });
  }
}
