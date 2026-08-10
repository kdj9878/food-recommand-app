import '../models/history_usage_consent.dart';

/// 회원의 검색·행동 이력 활용 동의를 조회하고 변경하는 저장소.
abstract interface class HistoryUsageConsentRepository {
  /// 현재 동의 상태와 서버 정책 버전을 조회.
  Future<HistoryUsageConsent> getHistoryUsageConsent();

  /// 현재 정책에 대한 동의 또는 철회를 저장.
  Future<HistoryUsageConsent> updateHistoryUsageConsent({
    required bool consented,
    String? policyVersion,
  });
}
