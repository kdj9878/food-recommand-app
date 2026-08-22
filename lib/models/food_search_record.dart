/// 서버에 저장된 확정 검색 세션 정보.
class FoodSearchRecord {
  /// 검색 세션 식별자와 서버 기록 결과로 확정 검색 정보 생성
  const FoodSearchRecord({
    this.searchSessionId,
    required this.duplicate,
    this.searchedAt,
    this.recorded = true,
  });

  /// 확정 검색과 선택 이벤트를 연결하는 검색 세션 ID
  final String? searchSessionId;

  /// 중복 제거 정책으로 기존 검색 세션이 재사용됐는지 여부
  final bool duplicate;

  /// 서버가 기록한 검색 확정 시각
  final DateTime? searchedAt;

  /// 서버가 검색 이력을 실제로 저장했는지 여부
  final bool recorded;
}
