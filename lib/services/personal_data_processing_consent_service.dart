import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../models/consent_type.dart';
import '../models/optional_consent.dart';
import 'advertising_identifier_service.dart';

/// 선택 동의에 따른 앱 내 개인정보 처리 허용 상태.
class PersonalDataProcessingConsentService extends ChangeNotifier {
  /// 앱 전역에서 공유하는 개인정보 처리 동의 상태.
  static final instance = PersonalDataProcessingConsentService();

  bool _personalizedAdsAllowed = false;
  bool _crashDiagnosticsAllowed = false;
  int _diagnosticsRevision = 0;
  Future<void> Function(bool enabled)? _crashDiagnosticsHandler;

  /// 맞춤형 광고와 광고 식별자 처리 허용 여부.
  bool get personalizedAdsAllowed => _personalizedAdsAllowed;

  /// 오류·진단 데이터 처리 허용 여부.
  bool get crashDiagnosticsAllowed => _crashDiagnosticsAllowed;

  /// 현재 맞춤형 광고 동의에 맞는 광고 요청.
  AdRequest createAdRequest() =>
      AdRequest(nonPersonalizedAds: !_personalizedAdsAllowed);

  /// Crashlytics 수집 설정 변경 함수 연결.
  ///
  /// 연결 직후에는 동의 미확정 상태를 전달하지 않고 서버 조회·게스트 확정까지 대기
  Future<void> setCrashDiagnosticsHandler(
    Future<void> Function(bool enabled) handler,
  ) async {
    _crashDiagnosticsHandler = handler;
  }

  /// 서버에서 조회한 현재 선택 동의 목록 반영.
  Future<void> applyConsents(Iterable<OptionalConsent> consents) async {
    var personalizedAdsAllowed = false;
    var crashDiagnosticsAllowed = false;
    for (final consent in consents) {
      switch (consent.type) {
        case ConsentType.personalizedAds:
          personalizedAdsAllowed = consent.agreed;
        case ConsentType.crashDiagnostics:
          crashDiagnosticsAllowed = consent.agreed;
        case ConsentType.googleProfile:
        case ConsentType.serviceTerms:
        case ConsentType.privacyProcessing:
        case ConsentType.historyUsage:
          break;
      }
    }
    await _update(
      personalizedAdsAllowed: personalizedAdsAllowed,
      crashDiagnosticsAllowed: crashDiagnosticsAllowed,
      forceDiagnosticsUpdate: true,
    );
  }

  /// 서버 저장이 완료된 개별 선택 동의 반영.
  Future<void> applyDecision(ConsentType type, bool agreed) async {
    switch (type) {
      case ConsentType.personalizedAds:
        await _update(personalizedAdsAllowed: agreed);
      case ConsentType.crashDiagnostics:
        await _update(crashDiagnosticsAllowed: agreed);
      case ConsentType.googleProfile:
      case ConsentType.serviceTerms:
      case ConsentType.privacyProcessing:
      case ConsentType.historyUsage:
        break;
    }
  }

  /// 로그아웃·탈퇴·게스트 전환에 따른 선택 동의 초기화.
  Future<void> reset() async {
    await _update(
      personalizedAdsAllowed: false,
      crashDiagnosticsAllowed: false,
      forceDiagnosticsUpdate: true,
    );
  }

  Future<void> _update({
    bool? personalizedAdsAllowed,
    bool? crashDiagnosticsAllowed,
    bool forceDiagnosticsUpdate = false,
  }) async {
    final previousPersonalizedAdsAllowed = _personalizedAdsAllowed;
    final nextPersonalizedAdsAllowed =
        personalizedAdsAllowed ?? _personalizedAdsAllowed;
    final nextCrashDiagnosticsAllowed =
        crashDiagnosticsAllowed ?? _crashDiagnosticsAllowed;
    final adsChanged =
        nextPersonalizedAdsAllowed != previousPersonalizedAdsAllowed;
    final diagnosticsRequested =
        crashDiagnosticsAllowed != null || forceDiagnosticsUpdate;
    final diagnosticsRevision = diagnosticsRequested
        ? ++_diagnosticsRevision
        : _diagnosticsRevision;

    if (!nextCrashDiagnosticsAllowed) {
      // 비동기 보고서 정리 중 새 오류가 기록되지 않도록 철회 즉시 차단
      _crashDiagnosticsAllowed = false;
    }
    if (diagnosticsRequested) {
      await _crashDiagnosticsHandler?.call(nextCrashDiagnosticsAllowed);
    }
    _personalizedAdsAllowed = nextPersonalizedAdsAllowed;
    if (diagnosticsRevision == _diagnosticsRevision) {
      _crashDiagnosticsAllowed = nextCrashDiagnosticsAllowed;
    }
    if (adsChanged) {
      notifyListeners();
    }
    if (!previousPersonalizedAdsAllowed && nextPersonalizedAdsAllowed) {
      assert(() {
        unawaited(AdvertisingIdentifierService.logCurrentInfo());
        return true;
      }());
    }
  }
}
