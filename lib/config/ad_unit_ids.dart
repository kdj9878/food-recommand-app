import 'dart:io';

import 'package:flutter/foundation.dart';

import 'api_config.dart';
import 'app_env.dart';

/// 빌드 모드와 플랫폼에 맞는 AdMob 광고 단위 선택
class AdUnitIds {
  const AdUnitIds._();

  static const _testAndroidBanner = 'ca-app-pub-3940256099942544/6300978111';
  static const _testAndroidInterstitial =
      'ca-app-pub-3940256099942544/1033173712';
  static const _testIosBanner = 'ca-app-pub-3940256099942544/2934735716';
  static const _testIosInterstitial = 'ca-app-pub-3940256099942544/4411468910';

  static IosProductionAdUnits? _productionIos;

  /// 광고 화면 생성 전에 운영 환경의 iOS 광고 단위 적용
  ///
  /// iOS Release에서만 필수 설정을 검증하며 테스트 광고 빌드는 설정 불필요
  static void configure(AppEnv env) {
    if (Platform.isIOS && kReleaseMode) {
      _productionIos = IosProductionAdUnits.fromEnv(env);
    }
  }

  /// 음식 상세 화면에 표시할 현재 플랫폼의 배너 광고 단위 ID
  static String get detailBanner {
    if (Platform.isIOS) {
      return kReleaseMode ? _productionIos!.banner : _testIosBanner;
    }
    return _testAndroidBanner;
  }

  /// 추천 목록 초기화 시 표시할 현재 플랫폼의 전면 광고 단위 ID
  static String get recommendationResetInterstitial {
    if (Platform.isIOS) {
      return kReleaseMode ? _productionIos!.interstitial : _testIosInterstitial;
    }
    return _testAndroidInterstitial;
  }
}

/// 로컬 운영 설정에서 검증한 iOS 배너·전면 광고 단위
class IosProductionAdUnits {
  const IosProductionAdUnits._(this.banner, this.interstitial);

  /// 누락·형식 오류·서로 다른 게시자의 광고 단위에 설정 오류 발생
  factory IosProductionAdUnits.fromEnv(AppEnv env) {
    final banner = env.iosBannerAdUnitId;
    final interstitial = env.iosInterstitialAdUnitId;
    final pattern = RegExp(r'^ca-app-pub-(\d{16})/\d{10}$');
    final bannerMatch = pattern.firstMatch(banner);
    final interstitialMatch = pattern.firstMatch(interstitial);
    if (bannerMatch == null ||
        interstitialMatch == null ||
        bannerMatch.group(1) != interstitialMatch.group(1) ||
        banner == interstitial) {
      throw const AppConfigurationException('운영 iOS 광고 단위 설정이 필요합니다.');
    }
    return IosProductionAdUnits._(banner, interstitial);
  }

  /// 음식 상세 화면의 운영 배너 광고 단위
  final String banner;

  /// 추천 목록 초기화 시 표시할 운영 전면 광고 단위
  final String interstitial;
}
