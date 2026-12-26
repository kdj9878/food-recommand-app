import '../l10n/l10n.dart';

/// 앱 출시 또는 독립적인 서버·음식 업데이트 내역
class ReleaseNote {
  /// 서버가 제공한 공개 내역과 순서가 있는 변경 목록으로 생성
  const ReleaseNote({
    required this.id,
    required this.title,
    required this.publishedAt,
    required this.changes,
    this.appVersion,
  });

  /// 내역 식별자
  final int id;

  /// 업데이트 요약
  final String title;

  /// 관련 앱 버전, 독립적인 서비스 변경은 null
  final String? appVersion;

  /// UTC 공개 시각
  final DateTime publishedAt;

  /// 서버가 지정한 표시 순서의 변경 설명
  final List<ReleaseChange> changes;
}

/// 서비스 영역별 변경 설명
class ReleaseChange {
  /// 영역 코드와 사용자용 설명으로 생성
  const ReleaseChange({required this.category, required this.description});

  /// APP, SERVER, FOOD 또는 향후 추가되는 영역 코드
  final String category;

  /// 사용자에게 표시할 변경 설명
  final String description;

  /// 알 수 없는 영역은 일반 변경으로 표시하는 이름
  String get label => switch (category) {
    'APP' => appL10n.releaseApp,
    'SERVER' => appL10n.releaseServer,
    'FOOD' => appL10n.releaseFood,
    _ => appL10n.releaseChange,
  };
}

/// 상세 내역과 다음 조회 위치를 포함한 페이지
class ReleaseNotesPage {
  /// 마지막 페이지의 [nextCursor]는 null
  const ReleaseNotesPage({required this.items, this.nextCursor});

  /// 최신순 업데이트 내역
  final List<ReleaseNote> items;

  /// 후속 조회에 그대로 전달할 커서
  final String? nextCursor;
}
