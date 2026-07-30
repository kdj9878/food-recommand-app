import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../config/ad_unit_ids.dart';

/// 추천 리스트 초기화 흐름에서 사용하는 전면 광고 로더입니다.
class InterstitialAdService {
  InterstitialAd? _ad;
  bool _isLoading = false;

  /// 준비된 광고가 없을 때 전면 광고 로드를 시작
  void load() {
    if (_ad != null || _isLoading) {
      return;
    }

    _isLoading = true;
    InterstitialAd.load(
      adUnitId: AdUnitIds.recommendationResetInterstitial,
      request: const AdRequest(),
      adLoadCallback: InterstitialAdLoadCallback(
        onAdLoaded: (ad) {
          _isLoading = false;
          _ad = ad;
        },
        onAdFailedToLoad: (error) {
          debugPrint('AdMob 전면 광고를 불러오지 못했습니다: $error');
          _isLoading = false;
          _ad = null;
        },
      ),
    );
  }

  /// 준비된 전면 광고를 표시하고 닫힐 때까지 대기
  Future<void> showIfReady() async {
    final ad = _ad;
    if (ad == null) {
      load();
      return;
    }

    _ad = null;
    final closed = Completer<void>();
    ad.fullScreenContentCallback = FullScreenContentCallback(
      onAdDismissedFullScreenContent: (ad) {
        ad.dispose();
        if (!closed.isCompleted) {
          closed.complete();
        }
        load();
      },
      onAdFailedToShowFullScreenContent: (ad, error) {
        debugPrint('AdMob 전면 광고를 표시하지 못했습니다: $error');
        ad.dispose();
        if (!closed.isCompleted) {
          closed.complete();
        }
        load();
      },
    );
    ad.show();

    await closed.future.timeout(
      const Duration(seconds: 30),
      onTimeout: () {
        ad.dispose();
        load();
      },
    );
  }

  /// 준비된 광고 리소스를 해제
  void dispose() {
    _ad?.dispose();
    _ad = null;
  }
}
