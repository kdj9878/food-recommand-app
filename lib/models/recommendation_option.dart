/// 추천 음식 설정에서 사용하는 코드/이름 옵션입니다.
class RecommendationOption {
  /// 추천 옵션을 만듭니다.
  const RecommendationOption({required this.code, required this.name});

  /// 서버와 DB에서 사용하는 코드값입니다.
  final String code;

  /// 화면에 표시하는 이름입니다.
  final String name;
}
