/// 사용자 레시피 탭에 표시할 레시피 게시물 메타데이터입니다.
class UserRecipe {
  /// 사용자 레시피 목록 항목을 만듭니다.
  const UserRecipe({
    required this.title,
    required this.userName,
    required this.postedAgo,
    required this.likes,
    required this.views,
    required this.thumbnailUrl,
  });

  /// 카드의 주요 텍스트로 표시할 레시피 제목입니다.
  final String title;

  /// 레시피를 작성한 사용자 이름입니다.
  final String userName;

  /// `3일 전`처럼 표시할 상대 게시 시점 문구입니다.
  final String postedAgo;

  /// 카드에 표시할 추천 수 문구입니다.
  final String likes;

  /// 카드에 표시할 조회수 문구입니다.
  final String views;

  /// 원격 썸네일 이미지 URL입니다.
  final String thumbnailUrl;
}
