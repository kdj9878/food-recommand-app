import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../config/ad_unit_ids.dart';
import 'ad_lifecycle_trace.dart';
import 'personal_data_processing_consent_service.dart';

/// 추천 리스트 초기화 흐름에서 사용하는 전면 광고 로더.
class InterstitialAdService {
  /// 동의 변경 시 준비된 광고를 교체하는 전면 광고 서비스 생성.
  InterstitialAdService() {
    PersonalDataProcessingConsentService.instance.addListener(
      _handleAdvertisingConsentChanged,
    );
  }

  InterstitialAd? _ad;
  AdLifecycleTrace? _adTrace;
  bool _isLoading = false;
  int _requestRevision = 0;

  /// 준비된 광고가 없을 때 전면 광고 로드를 시작
  void load() {
    if (_ad != null || _isLoading) {
      return;
    }

    _isLoading = true;
    final requestRevision = _requestRevision;
    final request = PersonalDataProcessingConsentService.instance
        .createAdRequest();
    final trace = AdLifecycleTrace(
      format: 'interstitial',
      revision: requestRevision,
      nonPersonalized: request.nonPersonalizedAds == true,
    );
    trace.log('load_started');
    InterstitialAd.load(
      adUnitId: AdUnitIds.recommendationResetInterstitial,
      request: request,
      adLoadCallback: InterstitialAdLoadCallback(
        onAdLoaded: (ad) {
          trace.log('loaded');
          if (requestRevision != _requestRevision) {
            trace.log('dispose_requested', reason: 'stale_response');
            ad.dispose();
            return;
          }
          _isLoading = false;
          _ad = ad;
          _adTrace = trace;
        },
        onAdFailedToLoad: (error) {
          trace.log('load_failed');
          if (requestRevision != _requestRevision) {
            return;
          }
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
    final trace = _adTrace;
    _adTrace = null;
    final closed = Completer<void>();
    ad.fullScreenContentCallback = FullScreenContentCallback(
      onAdShowedFullScreenContent: (_) => trace?.log('shown'),
      onAdImpression: (_) => trace?.log('impression'),
      onAdDismissedFullScreenContent: (ad) {
        trace?.log('dismissed');
        trace?.log('dispose_requested', reason: 'dismissed');
        ad.dispose();
        if (!closed.isCompleted) {
          closed.complete();
        }
        load();
      },
      onAdFailedToShowFullScreenContent: (ad, error) {
        trace?.log('show_failed');
        trace?.log('dispose_requested', reason: 'show_failed');
        debugPrint('AdMob 전면 광고를 표시하지 못했습니다: $error');
        ad.dispose();
        if (!closed.isCompleted) {
          closed.complete();
        }
        load();
      },
    );
    trace?.log('show_requested');
    ad.show();

    await closed.future.timeout(
      const Duration(seconds: 30),
      onTimeout: () {
        trace?.log('dispose_requested', reason: 'show_timeout');
        ad.dispose();
        load();
      },
    );
  }

  /// 준비된 광고 리소스를 해제
  void dispose() {
    PersonalDataProcessingConsentService.instance.removeListener(
      _handleAdvertisingConsentChanged,
    );
    _ad?.dispose();
    _adTrace?.log('dispose_requested', reason: 'service_disposed');
    _adTrace = null;
    _ad = null;
  }

  void _handleAdvertisingConsentChanged() {
    _requestRevision += 1;
    _isLoading = false;
    _adTrace?.log('dispose_requested', reason: 'consent_changed');
    _adTrace = null;
    _ad?.dispose();
    _ad = null;
    load();
  }
}
