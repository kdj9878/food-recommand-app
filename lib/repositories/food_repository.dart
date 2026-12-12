import '../models/food_item.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/mukbang_video.dart';
import '../models/recommendation_filter.dart';
import '../models/recommendation_preferences.dart';
import '../models/sort_option.dart';

/// 추천 음식 데이터를 제공하는 저장소 인터페이스.
abstract class FoodRepository {
  /// [filter] 조건에 맞는 추천 음식 목록을 반환.
  ///
  /// 조건이 비어 있으면 전체 추천 후보를 대상으로 하며, 조회 실패 시
  /// [FoodApiException]을 던질 수 있음.
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  });

  /// [food]의 식별자로 조회한 최신 상세 정보를 반환.
  ///
  /// 조회 실패 시 [FoodApiException]을 던질 수 있음.
  Future<FoodItem> getFoodDetail(FoodItem food);

  /// 전체 음식 목록에서 [filter]와 일치하는 음식을 반환.
  ///
  /// 조회 실패 시 [FoodApiException]을 던질 수 있음.
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter);

  /// [filter]와 일치하는 전체 음식 건수를 반환
  ///
  /// 목록의 최대 반환 개수와 무관하며 조회 실패 시 [FoodApiException] 발생 가능
  Future<int> countFoods(FoodSearchFilter filter);

  /// 음식 검색 필터 옵션 목록을 반환.
  Future<FoodSearchOptions> getFoodSearchOptions();

  /// 추천 음식 조건 옵션 목록을 반환.
  Future<RecommendationPreferences> getRecommendationPreferences();

  /// 사용자가 좋아요 한 음식 목록을 반환.
  Future<List<FoodItem>> getLikedFoods();

  /// [food]를 좋아요 목록에 추가하고 서버 반영이 끝나면 완료.
  Future<void> addLikedFood(FoodItem food);

  /// [food]를 좋아요 목록에서 제거하고 서버 반영이 끝나면 완료.
  Future<void> removeLikedFood(FoodItem food);

  /// [food]의 먹방 영상 중 [sortOption] 기준으로 정렬된 한 페이지를 반환.
  ///
  /// [page]는 0부터 시작하며 [size]는 한 번에 요청할 최대 영상 수.
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  });
}

/// 추천 음식 API 호출 실패를 나타냄.
class FoodApiException implements Exception {
  /// 예외 메시지를 가진 API 예외를 생성
  const FoodApiException(this.message);

  /// 사용자에게 표시할 메시지.
  final String message;

  @override
  String toString() => message;
}
