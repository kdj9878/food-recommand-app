import 'package:flutter/foundation.dart';

import 'api_config.dart';
import 'app_env.dart';
import 'build_features.dart';

/// 빌드 모드와 플랫폼에 맞는 AdMob 광고 단위 선택
class AdUnitIds {
  const AdUnitIds._();

  static const _testAndroidBanner = 'ca-app-pub-3940256099942544/6300978111';
  static const _testAndroidInterstitial =
      'ca-app-pub-3940256099942544/1033173712';
  static const _testIosBanner = 'ca-app-pub-3940256099942544/2934735716';
  static const _testIosInterstitial = 'ca-app-pub-3940256099942544/4411468910';

  static ProductionAdUnits? _production;
  static bool _productionEnabled = kReleaseMode;

  /// 광고 화면 생성 전에 현재 플랫폼의 운영 광고 단위 적용
  ///
  /// [releaseMode]는 빌드 모드 검증용. Android 개발 환경 Release는 테스트 광고 사용
  /// 운영 설정 누락·오류 시 테스트 광고로 대체하지 않고 초기화 중단
  static void configure(AppEnv env, {bool releaseMode = kReleaseMode}) {
    _productionEnabled =
        releaseMode &&
        !(defaultTargetPlatform == TargetPlatform.android &&
            BuildFeatures.crashlyticsTestEnabled);
    _production = null;
    _production = _productionEnabled
        ? ProductionAdUnits.fromEnv(env, platform: defaultTargetPlatform)
        : null;
  }

  /// 음식 상세 화면에 표시할 현재 플랫폼의 배너 광고 단위 ID
  static String get detailBanner {
    if (_productionEnabled) return _production!.banner;
    return defaultTargetPlatform == TargetPlatform.iOS
        ? _testIosBanner
        : _testAndroidBanner;
  }

  /// 추천 목록 초기화 시 표시할 현재 플랫폼의 전면 광고 단위 ID
  static String get recommendationResetInterstitial {
    if (_productionEnabled) return _production!.interstitial;
    return defaultTargetPlatform == TargetPlatform.iOS
        ? _testIosInterstitial
        : _testAndroidInterstitial;
  }
}

/// 로컬 운영 설정에서 검증한 플랫폼별 배너·전면 광고 단위
class ProductionAdUnits {
  const ProductionAdUnits._(this.banner, this.interstitial);

  /// 누락·형식 오류·서로 다른 게시자의 광고 단위에 설정 오류 발생
  factory ProductionAdUnits.fromEnv(
    AppEnv env, {
    required TargetPlatform platform,
  }) {
    final android = platform == TargetPlatform.android;
    final banner = android ? env.androidBannerAdUnitId : env.iosBannerAdUnitId;
    final interstitial = android
        ? env.androidInterstitialAdUnitId
        : env.iosInterstitialAdUnitId;
    final pattern = RegExp(r'^ca-app-pub-(\d{16})/\d{10}$');
    final bannerMatch = pattern.firstMatch(banner);
    final interstitialMatch = pattern.firstMatch(interstitial);
    if (bannerMatch == null ||
        interstitialMatch == null ||
        bannerMatch.group(1) != interstitialMatch.group(1) ||
        banner == interstitial ||
        (android &&
            (bannerMatch.group(1) == '3940256099942544' ||
                RegExp(
                      r'^ca-app-pub-(\d{16})~\d{10}$',
                    ).firstMatch(env.androidAdMobAppId)?.group(1) !=
                    bannerMatch.group(1)))) {
      throw AppConfigurationException(
        '운영 ${android ? 'Android' : 'iOS'} 광고 설정이 필요합니다.',
      );
    }
    return ProductionAdUnits._(banner, interstitial);
  }

  /// 음식 상세 화면의 운영 배너 광고 단위
  final String banner;

  /// 추천 목록 초기화 시 표시할 운영 전면 광고 단위
  final String interstitial;
}
