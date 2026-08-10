/// 목록 화면에서 사용할 정렬 기준.
enum SortOption {
  /// 최신 항목이 먼저 오도록 백엔드에 요청하는 기준.
  latest('최신순'),

  /// 추천 수가 높은 항목이 먼저 오도록 백엔드에 요청하는 기준.
  likes('추천순'),

  /// 조회수가 높은 항목이 먼저 오도록 백엔드에 요청하는 기준.
  views('조회수순');

  /// 정렬 기준의 화면 표시 이름.
  const SortOption(this.label);

  /// 사용자에게 보여줄 정렬 기준 이름.
  final String label;
}
