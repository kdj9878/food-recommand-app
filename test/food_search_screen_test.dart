import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/recommendation_option.dart';
import 'package:recommend_food_app/models/food_search_record.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/food_search_history_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/food_search_screen.dart';

import 'helpers/deferred_food_repository.dart';
import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('작은 화면에서도 필터 선택 후 긴 태그 목록 끝까지 접근하고 다중 선택 유지', (tester) async {
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final repository = _LongOptionsRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    for (final selection in [('요리 유형', 'CN'), ('카테고리', 'SOUP')]) {
      await tester.tap(find.byKey(ValueKey('searchOption-${selection.$1}')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(ValueKey('filterOption-${selection.$2}')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('선택 완료'));
      await tester.pumpAndSettle();
    }
    final tagField = find.byKey(const ValueKey('searchOption-태그'));
    await tester.ensureVisible(tagField);
    await tester.pumpAndSettle();
    await tester.tap(tagField);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('filterOption-T0')));
    await tester.pumpAndSettle();
    final list = find.byKey(const ValueKey('filterOptionList'));
    final last = find.byKey(const ValueKey('filterOption-T39'));
    await tester.scrollUntilVisible(
      last,
      200,
      scrollable: find.descendant(of: list, matching: find.byType(Scrollable)),
    );
    await tester.pumpAndSettle();
    expect(last.hitTestable(), findsOneWidget);
    await tester.tap(last);
    await tester.pumpAndSettle();
    expect(tester.widget<CheckboxListTile>(last).value, isTrue);
    expect(find.text('조회 대상 98개').hitTestable(), findsOneWidget);
    expect(find.text('선택 완료').hitTestable(), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.byType(InputChip), findsNWidgets(4));
    expect(find.text('음식 98개 검색'), findsOneWidget);
    await tester.ensureVisible(tagField);
    await tester.pumpAndSettle();
    await tester.tap(tagField);
    await tester.pumpAndSettle();
    final first = find.byKey(const ValueKey('filterOption-T0'));
    expect(tester.widget<CheckboxListTile>(first).value, isTrue);
    await tester.tap(first);
    await tester.pumpAndSettle();
    expect(find.text('조회 대상 99개'), findsOneWidget);
    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();
    expect(find.byType(InputChip), findsNWidgets(3));
    expect(tester.takeException(), isNull);
  });

  testWidgets('바텀시트에서 건수 로딩·실패·재시도·전체 해제 상태를 표시', (tester) async {
    final repository = _DeferredCountRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('searchOption-태그')));
    await tester.pumpAndSettle();
    Finder inSheet(String text) => find.descendant(
      of: find.byType(BottomSheet),
      matching: find.text(text),
    );
    expect(inSheet('검색 조건을 선택해 주세요.'), findsOneWidget);
    final option = find.byKey(const ValueKey('filterOption-SPICY'));
    await tester.tap(option);
    await tester.pumpAndSettle();
    expect(inSheet('조회 대상 확인 중…'), findsOneWidget);
    repository.requests[0].completeError(const FoodApiException('실패'));
    await tester.pumpAndSettle();
    expect(inSheet('조회 대상 건수를 불러오지 못했어요.'), findsOneWidget);
    await tester.tap(inSheet('건수 다시 확인'));
    await tester.pump();
    repository.requests[1].complete(0);
    await tester.pumpAndSettle();
    expect(inSheet('조회 대상 0개'), findsOneWidget);
    await tester.tap(option);
    await tester.pumpAndSettle();
    expect(inSheet('검색 조건을 선택해 주세요.'), findsOneWidget);
    expect(repository.requests.length, 2);
    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('confirmFoodSearchButton')), findsNothing);
  });

  testWidgets('조회 대상 25개를 모두 표시하고 마지막 음식까지 접근 가능', (tester) async {
    final repository = _ManyFoodsRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
          historyUsageConsented: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '결과');
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();
    expect(find.text('음식 25개 검색'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();
    expect(repository.recordedResultCount, 25);
    final last = find.byKey(const ValueKey('foodSearchResult-결과24'));
    await tester.scrollUntilVisible(
      last,
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.pumpAndSettle();
    expect(last.hitTestable(), findsOneWidget);
    await tester.tap(last);
    await tester.pumpAndSettle();
    expect(repository.selectedPosition, 24);
  });

  testWidgets('커서·선택 영역·조합 상태 변경은 건수 요청과 검색 결과를 초기화하지 않음', (tester) async {
    final repository = _DeferredCountRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 150));
    final controller = tester
        .widget<TextField>(find.byType(TextField))
        .controller!;
    controller.selection = const TextSelection.collapsed(offset: 0);
    await tester.pump(const Duration(milliseconds: 150));
    // 커서 이동 때문에 기존 300ms 입력 대기가 다시 시작되지 않는지 확인
    expect(repository.requests.length, 1);
    repository.requests.single.complete(42);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
    await tester.pumpAndSettle();
    final result = find.byKey(const ValueKey('foodSearchResult-마라탕'));
    expect(result, findsOneWidget);

    controller.selection = const TextSelection(baseOffset: 0, extentOffset: 2);
    controller.value = controller.value.copyWith(
      composing: const TextRange(start: 0, end: 2),
    );
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();
    expect(repository.requests.length, 1);
    expect(find.text('음식 42개 검색'), findsOneWidget);
    expect(result, findsOneWidget);

    await tester.enterText(find.byType(TextField), '없는음식');
    await tester.pump();
    expect(result, findsNothing);
    expect(find.text('조회 대상 확인 중…'), findsOneWidget);
    await tester.pump(const Duration(milliseconds: 300));
    expect(repository.requests.length, 2);
    repository.requests.last.complete(0);
    await tester.pumpAndSettle();
    expect(find.text('음식 0개 검색'), findsOneWidget);
  });

  testWidgets('필터 선택·해제 시 조합 건수만 갱신하고 확정 전 이력과 결과는 없음', (tester) async {
    final repository = _SearchHistoryFoodRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
          historyUsageConsented: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('조회 대상'), findsNothing);
    for (final selection in [
      ('요리 유형 선택', '중국'),
      ('카테고리 선택', '국물'),
      ('태그 선택', '매운맛'),
    ]) {
      await tester.tap(find.text(selection.$1));
      await tester.pumpAndSettle();
      await tester.tap(find.text(selection.$2).last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('선택 완료'));
      await tester.pumpAndSettle();
    }
    final filter = const FoodSearchFilter(
      cuisineTypeCodes: ['CN'],
      categoryCodes: ['SOUP'],
      tagCodes: ['SPICY'],
    );
    expect(
      find.text('음식 ${await repository.countFoods(filter)}개 검색'),
      findsOneWidget,
    );
    expect(repository.recordedFilter, isNull);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsNothing);
    for (var i = 0; i < 3; i++) {
      await tester.tap(
        find.descendant(
          of: find.byType(InputChip).first,
          matching: find.byIcon(Icons.close_rounded),
        ),
      );
      await tester.pumpAndSettle();
    }
    expect(find.textContaining('조회 대상'), findsNothing);
  });

  testWidgets('건수 입력 지연·오래된 응답·실패 재시도·0건 처리', (tester) async {
    final repository = _DeferredCountRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '이전');
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.text('조회 대상 확인 중…'), findsOneWidget);
    await tester.enterText(find.byType(TextField), '최신');
    await tester.pump(const Duration(milliseconds: 150));
    expect(repository.requests.length, 1);
    await tester.pump(const Duration(milliseconds: 150));
    repository.requests[1].complete(42);
    await tester.pumpAndSettle();
    expect(find.text('음식 42개 검색'), findsOneWidget);
    repository.requests[0].completeError(const FoodApiException('오래된 실패'));
    await tester.pumpAndSettle();
    expect(find.text('음식 42개 검색'), findsOneWidget);
    await tester.enterText(find.byType(TextField), '실패');
    await tester.pump(const Duration(milliseconds: 300));
    repository.requests[2].completeError(const FoodApiException('실패'));
    await tester.pumpAndSettle();
    expect(find.text('조회 대상 건수를 불러오지 못했어요.'), findsOneWidget);
    await tester.tap(find.text('건수 다시 확인'));
    await tester.pump();
    repository.requests[3].complete(0);
    await tester.pumpAndSettle();
    expect(find.text('음식 0개 검색'), findsOneWidget);
    await tester.enterText(find.byType(TextField), '해제');
    await tester.pump(const Duration(milliseconds: 300));
    await tester.enterText(find.byType(TextField), '');
    repository.requests[4].complete(99);
    await tester.pump();
    expect(find.textContaining('조회 대상'), findsNothing);
    await tester.enterText(find.byType(TextField), '닫기');
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpWidget(const SizedBox());
    repository.requests[5].complete(1);
    await tester.pump();
    expect(tester.takeException(), isNull);
  });

  testWidgets('작은 화면과 키보드에서도 건수와 검색 버튼은 필터 아래로 밀리지 않음', (tester) async {
    tester.view.physicalSize = const Size(320, 700);
    tester.view.devicePixelRatio = 1;
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetViewInsets);
    await tester.pumpWidget(
      MaterialApp(
        home: FoodSearchScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '마라');
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();
    expect(find.text('음식 1개 검색').hitTestable(), findsOneWidget);
    final button = find.byKey(const ValueKey('confirmFoodSearchButton'));
    expect(tester.getBottomRight(button).dy, lessThanOrEqualTo(400));
    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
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
    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();
    expect(find.textContaining('개 검색'), findsOneWidget);
    expect(find.byKey(const ValueKey('foodSearchResult-마라탕')), findsNothing);
    expect(repository.recordedFilter, isNull);

    await tester.ensureVisible(
      find.byKey(const ValueKey('confirmFoodSearchButton')),
    );
    await tester.pumpAndSettle();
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

  testWidgets('검색 필터는 바텀시트에서 선택하고 완료·외부 터치로 닫힘', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());
    await tester.tap(find.byTooltip('음식 검색'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('요리 유형 선택'));
    await tester.pumpAndSettle();
    expect(find.text('한국'), findsOneWidget);
    expect(find.text('중국'), findsOneWidget);

    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    expect(find.text('한국'), findsNothing);
    expect(find.text('중국'), findsNothing);

    await tester.tap(find.text('카테고리 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('국물'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();
    expect(find.text('국물'), findsWidgets);

    await tester.tap(find.text('태그 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('매운맛'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('닫기'));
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

class _DeferredCountRepository extends TestFoodRepository {
  final requests = <Completer<int>>[];

  @override
  Future<int> countFoods(FoodSearchFilter filter) {
    final request = Completer<int>();
    requests.add(request);
    return request.future;
  }
}

class _ManyFoodsRepository extends _SearchHistoryFoodRepository {
  @override
  Future<int> countFoods(FoodSearchFilter filter) async => 25;

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async =>
      List.generate(
        25,
        (index) => FoodItem(
          id: 'many-$index',
          name: '결과$index',
          cuisineType: 'KR',
          shortDescription: '설명',
          description: '상세 설명',
          imageUrl: mockFoods.first.imageUrl,
          tags: const [],
          videos: const [],
        ),
      );
}

class _LongOptionsRepository extends TestFoodRepository {
  @override
  Future<FoodSearchOptions> getFoodSearchOptions() async => FoodSearchOptions(
    cuisineTypes: const [RecommendationOption(code: 'CN', name: '중식')],
    categories: const [RecommendationOption(code: 'SOUP', name: '국물')],
    tags: List.generate(
      40,
      (index) => RecommendationOption(code: 'T$index', name: '태그 $index'),
    ),
  );

  @override
  Future<int> countFoods(FoodSearchFilter filter) async =>
      100 - filter.tagCodes.length;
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
