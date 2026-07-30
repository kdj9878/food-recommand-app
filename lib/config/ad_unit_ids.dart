import 'dart:io';

import 'package:flutter/foundation.dart';

/// 앱에서 사용하는 AdMob 광고 단위 ID입니다.
class AdUnitIds {
  const AdUnitIds._();

  static const _testAndroidBanner = 'ca-app-pub-3940256099942544/6300978111';
  static const _testAndroidInterstitial =
      'ca-app-pub-3940256099942544/1033173712';
  static const _testIosBanner = 'ca-app-pub-3940256099942544/2934735716';
  static const _testIosInterstitial = 'ca-app-pub-3940256099942544/4411468910';

  static const _productionIosBanner = 'ca-app-pub-5596812659800871/3117265267';
  static const _productionIosInterstitial =
      'ca-app-pub-5596812659800871/9108757302';

  /// 음식 상세 화면에 표시할 현재 플랫폼의 배너 광고 단위 ID
  static String get detailBanner {
    if (Platform.isIOS) {
      return kReleaseMode ? _productionIosBanner : _testIosBanner;
    }
    return _testAndroidBanner;
  }

  /// 추천 목록 초기화 시 표시할 현재 플랫폼의 전면 광고 단위 ID
  static String get recommendationResetInterstitial {
    if (Platform.isIOS) {
      return kReleaseMode ? _productionIosInterstitial : _testIosInterstitial;
    }
    return _testAndroidInterstitial;
  }
}
