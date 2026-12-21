import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../models/consent_type.dart';
import '../models/optional_consent.dart';
import 'advertising_identifier_service.dart';

/// 계정 세대·유형별 요청 순번·조회 시작 시 변경 세대를 보관하는 로컬 토큰
typedef ConsentRequestToken = ({
  int session,
  int request,
  int change,
  ConsentType? type,
});

/// 선택 동의에 따른 앱 내 개인정보 처리 허용 상태.
class PersonalDataProcessingConsentService extends ChangeNotifier {
  /// 앱 전역에서 공유하는 개인정보 처리 동의 상태.
  static final instance = PersonalDataProcessingConsentService();

  bool _personalizedAdsAllowed = false;
  bool _crashDiagnosticsAllowed = false;
  int _diagnosticsRevision = 0;
  int _sessionRevision = 0;
  int _changeRevision = 0;
  final Map<ConsentType?, int> _requestRevisions = {};
  Future<void> Function(bool enabled)? _crashDiagnosticsHandler;

  /// 맞춤형 광고와 광고 식별자 처리 허용 여부.
  bool get personalizedAdsAllowed => _personalizedAdsAllowed;

  /// 오류·진단 데이터 처리 허용 여부.
  bool get crashDiagnosticsAllowed => _crashDiagnosticsAllowed;

  /// 로그인 시작·로그아웃·탈퇴 초기화로 바뀌는 개인정보 처리 계정 세대
  int get sessionRevision => _sessionRevision;

  /// 비동기 인증 작업이 시작한 계정 세대의 유효 여부
  bool isCurrentSession(int session) => session == _sessionRevision;

  /// 네트워크 대기 전에 동의 요청 토큰 발급
  ///
  /// [type] 미지정은 전체 조회, 지정은 개별 저장. 저장 시작은 이전 전체 조회를
  /// 무효화하며 다른 유형의 저장은 서로 무효화하지 않음
  ConsentRequestToken beginRequest({ConsentType? type}) {
    if (type != null) _changeRevision++;
    final request = (_requestRevisions[type] ?? 0) + 1;
    _requestRevisions[type] = request;
    return (
      session: _sessionRevision,
      request: request,
      change: _changeRevision,
      type: type,
    );
  }

  /// 같은 계정의 최신 요청이며 조회 이후 저장 결정이 없는지 확인
  bool isCurrentRequest(ConsentRequestToken token) =>
      isCurrentSession(token.session) &&
      _requestRevisions[token.type] == token.request &&
      (token.type != null || token.change == _changeRevision);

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
  ///
  /// 네트워크 대기 전 발급한 [request]가 오래됐으면 변경 없이 종료
  Future<void> applyConsents(
    Iterable<OptionalConsent> consents, {
    ConsentRequestToken? request,
  }) async {
    if (request != null &&
        (request.type != null || !isCurrentRequest(request))) {
      return;
    }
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
      request: request,
    );
  }

  /// 서버 저장이 완료된 개별 선택 동의 반영.
  ///
  /// [request]가 다른 계정·유형·오래된 요청이면 변경 없이 종료
  Future<void> applyDecision(
    ConsentType type,
    bool agreed, {
    ConsentRequestToken? request,
  }) async {
    if (request != null &&
        (request.type != type || !isCurrentRequest(request))) {
      return;
    }
    _changeRevision++;
    switch (type) {
      case ConsentType.personalizedAds:
        await _update(personalizedAdsAllowed: agreed, request: request);
      case ConsentType.crashDiagnostics:
        await _update(crashDiagnosticsAllowed: agreed, request: request);
      case ConsentType.googleProfile:
      case ConsentType.serviceTerms:
      case ConsentType.privacyProcessing:
      case ConsentType.historyUsage:
        break;
    }
  }

  /// 로그아웃·탈퇴·게스트 전환에 따른 선택 동의 초기화.
  ///
  /// 이전 요청을 무효화하고 광고·오류 기록을 즉시 차단한 뒤 SDK 정리 완료 대기
  Future<void> reset() async {
    _sessionRevision++;
    _changeRevision++;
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
    ConsentRequestToken? request,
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
    // SDK 정리 대기와 무관한 광고 차단·교체 및 오래된 완료의 재활성화 방지
    _personalizedAdsAllowed = nextPersonalizedAdsAllowed;
    if (adsChanged) {
      notifyListeners();
    }
    if (!previousPersonalizedAdsAllowed && nextPersonalizedAdsAllowed) {
      assert(() {
        unawaited(AdvertisingIdentifierService.logCurrentInfo());
        return true;
      }());
    }
    if (diagnosticsRequested) {
      await _crashDiagnosticsHandler?.call(nextCrashDiagnosticsAllowed);
    }
    if (diagnosticsRevision == _diagnosticsRevision &&
        (request == null || isCurrentRequest(request))) {
      _crashDiagnosticsAllowed = nextCrashDiagnosticsAllowed;
    }
  }
}
