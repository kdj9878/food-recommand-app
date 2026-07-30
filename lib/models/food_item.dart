import 'ai_recipe.dart';
import 'mukbang_video.dart';

/// 추천 음식과 상세 화면에 표시할 콘텐츠를 담는 모델입니다.
class FoodItem {
  /// 음식 표시 문구, 이미지, 영상, 레시피 단계를 가진 음식 항목을 만듭니다.
  const FoodItem({
    required this.id,
    required this.name,
    required this.cuisineType,
    this.category = '',
    required this.shortDescription,
    required this.description,
    required this.imageUrl,
    required this.tags,
    required this.videos,
    this.aiRecipe,
  });

  /// 서버 음식 데이터를 식별하는 ID
  final String id;

  /// 화면에 표시할 음식 이름입니다.
  final String name;

  /// 음식 이름 위에 표시할 요리 유형 라벨입니다.
  final String cuisineType;

  /// 음식의 카테고리 라벨입니다.
  final String category;

  /// 추천 카드에 표시할 한 줄 요약 설명입니다.
  final String shortDescription;

  /// 설명 탭에 표시할 긴 소개 문구입니다.
  final String description;

  /// 추천 카드와 상세 상단 이미지에 사용할 원격 이미지 URL입니다.
  final String imageUrl;

  /// 음식의 맛이나 상황을 설명하는 키워드 라벨 목록입니다.
  final List<String> tags;

  /// 먹방 영상 탭에 표시할 영상 목록입니다.
  final List<MukbangVideo> videos;

  /// AI가 생성하거나 seed로 관리되는 레시피 상세 정보입니다.
  final AiRecipe? aiRecipe;
}
