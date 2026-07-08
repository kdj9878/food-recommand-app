import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../config/ad_unit_ids.dart';

/// 추천 리스트 초기화 흐름에서 사용하는 전면 광고 로더입니다.
class InterstitialAdService {
  InterstitialAd? _ad;
  bool _isLoading = false;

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
          debugPrint('AdMob interstitial failed to load: $error');
          _isLoading = false;
          _ad = null;
        },
      ),
    );
  }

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
        debugPrint('AdMob interstitial failed to show: $error');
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

  void dispose() {
    _ad?.dispose();
    _ad = null;
  }
}
