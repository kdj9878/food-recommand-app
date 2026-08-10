/// 음식 상세 화면의 먹방 영상 탭에 표시할 영상 메타데이터.
class MukbangVideo {
  /// 먹방 영상 목록 항목을 생성
  const MukbangVideo({
    required this.title,
    required this.creator,
    required this.uploadedAgo,
    required this.likes,
    required this.views,
    required this.thumbnailUrl,
    required this.videoUrl,
  });

  /// 카드의 주요 텍스트로 표시할 영상 제목.
  final String title;

  /// 크리에이터 또는 채널 이름.
  final String creator;

  /// `2일 전`처럼 표시할 상대 업로드 시점 문구.
  final String uploadedAgo;

  /// 카드에 표시할 추천 수 문구.
  final String likes;

  /// 카드에 표시할 조회수 문구.
  final String views;

  /// 원격 YouTube 썸네일 URL.
  final String thumbnailUrl;

  /// 클릭 시 이동할 YouTube 영상 URL.
  final String videoUrl;
}
