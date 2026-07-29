import '../models/food_search_filter.dart';
import '../models/food_search_record.dart';

/// 인증 회원의 확정 검색과 선택 행동을 저장하는 저장소입니다.
abstract interface class FoodSearchHistoryRepository {
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  });

  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  });
}
