import 'dart:io';

/// 앱에서 사용하는 AdMob 테스트 광고 단위 ID입니다.
class AdUnitIds {
  const AdUnitIds._();

  static String get detailBanner {
    if (Platform.isIOS) {
      return 'ca-app-pub-5596812659800871/3117265267';
    }
    return 'ca-app-pub-3940256099942544/6300978111';
  }

  static String get recommendationResetInterstitial {
    if (Platform.isIOS) {
      return 'ca-app-pub-5596812659800871~2378898664';
    }
    return 'ca-app-pub-3940256099942544/1033173712';
  }
}
