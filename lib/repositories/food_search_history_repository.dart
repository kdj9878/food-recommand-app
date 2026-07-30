import '../models/food_search_filter.dart';
import '../models/food_search_record.dart';

/// 인증 회원의 확정 검색과 선택 행동을 저장하는 저장소입니다.
abstract interface class FoodSearchHistoryRepository {
  /// 사용자가 확정한 검색 조건과 결과 수를 저장
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  });

  /// 확정 검색 결과에서 선택한 음식과 위치를 저장
  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  });
}
