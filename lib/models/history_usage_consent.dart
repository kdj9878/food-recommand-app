/// 서버에 저장된 검색·행동 이력 활용 동의 상태.
class HistoryUsageConsent {
  /// 동의 상태와 현재 정책 버전 및 상태 변경 시각으로 동의 정보 생성
  const HistoryUsageConsent({
    required this.consented,
    required this.currentPolicyVersion,
    this.policyVersion,
    this.agreedAt,
    this.withdrawnAt,
    this.updatedAt,
  });

  /// 현재 정책에 대한 유효한 동의 여부
  final bool consented;

  /// 마지막으로 동의한 정책 버전
  final String? policyVersion;

  /// 서버가 현재 요구하는 정책 버전
  final String currentPolicyVersion;

  /// 마지막 동의 시각
  final DateTime? agreedAt;

  /// 마지막 철회 시각
  final DateTime? withdrawnAt;

  /// 마지막 상태 변경 시각
  final DateTime? updatedAt;
}
