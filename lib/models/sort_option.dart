import '../l10n/l10n.dart';

/// 목록 화면에서 사용할 정렬 기준.
enum SortOption {
  /// 최신 항목이 먼저 오도록 백엔드에 요청하는 기준.
  latest,

  /// 추천 수가 높은 항목이 먼저 오도록 백엔드에 요청하는 기준.
  likes,

  /// 조회수가 높은 항목이 먼저 오도록 백엔드에 요청하는 기준.
  views;

  /// 사용자에게 보여줄 정렬 기준 이름.
  String get label => switch (this) {
    latest => appL10n.sortLatest,
    likes => appL10n.sortLikes,
    views => appL10n.sortViews,
  };
}
