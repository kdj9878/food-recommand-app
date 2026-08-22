import 'package:flutter/material.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../app/app_constants.dart';
import '../config/ad_unit_ids.dart';
import '../services/personal_data_processing_consent_service.dart';

/// 음식 상세 화면 하단에 표시하는 작은 배너 광고.
class AdBannerView extends StatefulWidget {
  /// 음식 상세 화면용 배너 광고 위젯 생성
  const AdBannerView({super.key});

  @override
  State<AdBannerView> createState() => _AdBannerViewState();
}

class _AdBannerViewState extends State<AdBannerView> {
  BannerAd? _ad;
  bool _isLoaded = false;
  int _requestRevision = 0;

  @override
  void initState() {
    super.initState();
    PersonalDataProcessingConsentService.instance.addListener(
      _handleAdvertisingConsentChanged,
    );
    _loadAd();
  }

  @override
  void dispose() {
    PersonalDataProcessingConsentService.instance.removeListener(
      _handleAdvertisingConsentChanged,
    );
    _ad?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final ad = _ad;
    if (!_isLoaded || ad == null) {
      return const SizedBox.shrink();
    }

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.only(top: 10, bottom: 8),
        child: Center(
          child: DecoratedBox(
            decoration: BoxDecoration(
              border: Border.all(color: AppColors.border),
              borderRadius: BorderRadius.circular(6),
            ),
            child: SizedBox(
              width: ad.size.width.toDouble(),
              height: ad.size.height.toDouble(),
              child: AdWidget(ad: ad),
            ),
          ),
        ),
      ),
    );
  }

  void _loadAd() {
    final requestRevision = _requestRevision;
    final ad = BannerAd(
      adUnitId: AdUnitIds.detailBanner,
      size: AdSize.banner,
      request: PersonalDataProcessingConsentService.instance.createAdRequest(),
      listener: BannerAdListener(
        onAdLoaded: (ad) {
          if (!mounted || requestRevision != _requestRevision) {
            ad.dispose();
            return;
          }
          setState(() {
            _ad = ad as BannerAd;
            _isLoaded = true;
          });
        },
        onAdFailedToLoad: (ad, error) {
          debugPrint('AdMob 배너를 불러오지 못했습니다: $error');
          ad.dispose();
        },
      ),
    );

    ad.load();
  }

  void _handleAdvertisingConsentChanged() {
    _requestRevision += 1;
    _ad?.dispose();
    _ad = null;
    _isLoaded = false;
    _loadAd();
  }
}
