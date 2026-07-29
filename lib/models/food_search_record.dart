/// 서버에 저장된 확정 검색 세션 정보입니다.
class FoodSearchRecord {
  const FoodSearchRecord({
    required this.searchSessionId,
    required this.duplicate,
    required this.searchedAt,
  });

  final String searchSessionId;
  final bool duplicate;
  final DateTime searchedAt;
}
