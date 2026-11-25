import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_record.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/food_search_history_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/food_search_screen.dart';

import 'helpers/deferred_food_repository.dart';
import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('음식 검색 화면을 열고 검색 결과를 선택', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.byType(TextField), findsNothing);
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('음식 이름을 입력하세요.'), findsOneWidget);
    expect(find.text('최근 검색어'), findsNothing);
    expect(find.text('인기 검색어'), findsNothing);
    expect(find.text('요리 유형'), findsOneWidget);
    expect(find.text('카테고리'), findsOneWidget);
    expect(find.text('태그'), findsOneWidget);
    expect(find.text('마라탕'), findsNothing);

    await tester.enterText(find.byType(TextField), '마라');
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsNothing);
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();
    expect(tester.testTextInput.isVisible, isFalse);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(find.text('마라탕'), findsOneWidget);
    expect(find.text('설명'), findsOneWidget);
  });

  testWidgets('음식 검색은 전체 음식 검색 결과를 사용', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(foodRepository: TestFoodRepository()),
    );
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('마라탕').hitTestable(), findsNothing);

    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsOneWidget);
  });

  testWidgets('로그인 회원이 키보드 검색을 확정하면 검색 이력을 저장', (tester) async {
    final repository = _SearchHistoryFoodRepository();
    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: repository,
        userProfile: const UserProfile.signedIn(),
      ),
    );
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();

    expect(repository.recordedFilter?.query, '마라');
    expect(repository.recordedResultCount, greaterThan(0));

    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(repository.selectedSearchSessionId, 'session-id');
    expect(repository.selectedFoodId, isNotEmpty);
    expect(repository.selectedPosition, greaterThanOrEqualTo(0));
  });

  testWidgets('로그인 회원이 필터 조건을 확정하면 선택 이벤트를 연결', (tester) async {
    final repository = _SearchHistoryFoodRepository();
    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: repository,
        userProfile: const UserProfile.signedIn(),
      ),
    );
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('요리 유형 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('중국'));
    await tester.pumpAndSettle();
    expect(find.text('이 조건으로 검색'), findsOneWidget);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsNothing);
    expect(repository.recordedFilter, isNull);

    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();

    expect(repository.recordedFilter?.query, isEmpty);
    expect(repository.recordedFilter?.cuisineTypeCodes, contains('CN'));
    expect(repository.recordedResultCount, greaterThan(0));

    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(repository.selectedSearchSessionId, 'session-id');
    expect(repository.selectedPosition, greaterThanOrEqualTo(0));
  });

  testWidgets('이력 활용 미동의 회원은 검색 및 선택 이벤트를 저장하지 않음', (tester) async {
    final repository = _SearchHistoryFoodRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
          historyUsageConsented: false,
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();

    expect(repository.recordedFilter, isNull);
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    expect(repository.selectedSearchSessionId, isNull);
    expect(repository.selectedFoodId, isNull);
  });

  testWidgets('검색 필터는 선택값을 표시하고 외부를 누르면 닫힘', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('요리 유형 선택'));
    await tester.pumpAndSettle();
    expect(find.text('한국'), findsOneWidget);
    expect(find.text('중국'), findsOneWidget);

    await tester.tap(find.byType(TextField));
    await tester.pumpAndSettle();
    expect(find.text('한국'), findsNothing);
    expect(find.text('중국'), findsNothing);

    await tester.tap(find.text('카테고리 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('국물'));
    await tester.pumpAndSettle();
    expect(find.text('국물'), findsWidgets);

    await tester.tap(find.text('태그 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('매운맛'));
    await tester.pumpAndSettle();
    expect(find.text('매운맛'), findsWidgets);
  });

  testWidgets('검색 상세에서 로그인 후 시스템 뒤로가기로 두 화면을 닫아도 회원 상태 유지', (tester) async {
    await tester.pumpWidget(
      const RecommendFoodApp(
        authRepository: MockAuthRepository(isRegistered: true),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Google로 계속하기'));
    await tester.pumpAndSettle();

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.byType(TextField), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.byType(TextField), findsNothing);
    expect(find.byTooltip('좋아요 한 음식'), findsOneWidget);
  });

  for (final consented in [true, false]) {
    testWidgets('검색 실패 후 재시도는 동의($consented)에 따라 검색과 선택 이력 저장', (tester) async {
      final repository = _RetrySearchHistoryFoodRepository();
      await tester.pumpWidget(
        MaterialApp(
          home: FoodSearchScreen(
            foodRepository: repository,
            authRepository: const MockAuthRepository(),
            userProfile: const UserProfile.signedIn(),
            historyUsageConsented: consented,
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), '마라');
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
      await tester.pumpAndSettle();
      expect(find.text('검색 실패'), findsOneWidget);
      expect(repository.recordedFilter, isNull);

      await tester.tap(find.text('다시 시도'));
      await tester.pumpAndSettle();
      expect(repository.searchAttempts, 2);
      expect(find.text('검색 실패'), findsNothing);
      expect(repository.recordedFilter?.query, consented ? '마라' : null);
      expect(
        repository.recordedResultCount,
        consented ? greaterThan(0) : isNull,
      );
      await tester.tap(find.byKey(const ValueKey('foodSearchResult-마라탕')));
      await tester.pumpAndSettle();
      expect(
        repository.selectedSearchSessionId,
        consented ? 'session-id' : null,
      );
      expect(repository.selectedFoodId, consented ? isNotEmpty : isNull);
      expect(
        repository.selectedPosition,
        consented ? greaterThanOrEqualTo(0) : isNull,
      );
    });
  }

  testWidgets('검색에 실패해도 필터를 계속 표시', (tester) async {
    await tester.pumpWidget(
      RecommendFoodApp(foodRepository: _SearchFailureFoodRepository()),
    );
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();

    expect(find.text('요리 유형'), findsOneWidget);
    expect(find.text('카테고리'), findsOneWidget);
    expect(find.text('태그'), findsOneWidget);
    expect(find.text('검색 실패'), findsOneWidget);
  });

  testWidgets('이전 검색 실패가 최신 검색 결과를 덮어쓰지 않음', (tester) async {
    final foodRepository = DeferredSearchFoodRepository();
    await tester.pumpWidget(RecommendFoodApp(foodRepository: foodRepository));
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), '이전 검색');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pump();
    await tester.enterText(find.byType(TextField), '최신 검색');
    await tester.pump();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pump();

    foodRepository.completeSearch('최신 검색', [mockFoods.first]);
    await tester.pump();
    expect(find.text(mockFoods.first.name), findsOneWidget);

    foodRepository.failSearch('이전 검색', '이전 검색 실패');
    await tester.pump();
    expect(find.text(mockFoods.first.name), findsOneWidget);
    expect(find.text('이전 검색 실패'), findsNothing);
  });
}

class _SearchHistoryFoodRepository extends TestFoodRepository
    implements FoodSearchHistoryRepository {
  FoodSearchFilter? recordedFilter;
  int? recordedResultCount;
  String? selectedSearchSessionId;
  String? selectedFoodId;
  int? selectedPosition;

  @override
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  }) async {
    recordedFilter = filter;
    recordedResultCount = resultCount;
    return FoodSearchRecord(
      searchSessionId: 'session-id',
      duplicate: false,
      searchedAt: DateTime.utc(2026, 7, 29),
    );
  }

  @override
  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  }) async {
    selectedSearchSessionId = searchSessionId;
    selectedFoodId = foodId;
    selectedPosition = position;
  }
}

class _SearchFailureFoodRepository extends TestFoodRepository {
  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
    throw const FoodApiException('검색 실패');
  }
}

class _RetrySearchHistoryFoodRepository extends _SearchHistoryFoodRepository {
  int searchAttempts = 0;

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
    searchAttempts += 1;
    if (searchAttempts == 1) throw const FoodApiException('검색 실패');
    return super.searchFoods(filter);
  }
}
