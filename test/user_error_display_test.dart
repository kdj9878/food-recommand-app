import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/member_recommendation_preferences.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/recommendation_preferences.dart';
import 'package:recommend_food_app/models/recommendation_option.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/food_detail_screen.dart';
import 'package:recommend_food_app/screens/food_search_screen.dart';
import 'package:recommend_food_app/screens/liked_foods_screen.dart';
import 'package:recommend_food_app/screens/recommendation_list_settings_screen.dart';

import 'helpers/test_food_repository.dart';

void main() {
  for (final operation in [
    'options',
    'search',
    'liked',
    'settings',
    'detail',
  ]) {
    testWidgets('$operation 화면에서 예상하지 못한 오류 원문 미노출', (tester) async {
      final repository = _FailingRepository(operation);
      final screen = switch (operation) {
        'options' || 'search' => FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.guest(),
        ),
        'liked' => LikedFoodsScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
        'settings' => RecommendationListSettingsScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
        ),
        _ => FoodDetailScreen(
          food: mockFoods.first,
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      };
      await tester.pumpWidget(MaterialApp(home: screen));
      await tester.pumpAndSettle();
      if (operation == 'search') {
        await tester.enterText(find.byType(TextField), '라멘');
        await tester.pump();
        await tester.tap(find.byKey(const ValueKey('confirmFoodSearchButton')));
        await tester.pumpAndSettle();
      }
      final expected = switch (operation) {
        'options' => '검색 조건',
        'search' => '검색 결과',
        'liked' => '좋아요 한 음식',
        'settings' => '추천 설정',
        _ => '음식 상세 정보',
      };
      final particle = ['options', 'liked', 'settings'].contains(operation)
          ? '을'
          : '를';
      expect(
        find.text('$expected$particle 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'),
        findsOneWidget,
      );
      expect(find.textContaining('internal-sensitive-reason'), findsNothing);
    });
  }

  testWidgets('추천 설정 저장 오류 시 입력 보존과 안전한 재시도 안내', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: RecommendationListSettingsScreen(
          foodRepository: _FailingRepository('save'),
          authRepository: _FailingSaveAuthRepository(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('일본'));
    await tester.pump();
    await tester.tap(find.text('저장'));
    await tester.pumpAndSettle();
    expect(find.text('추천 설정을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'), findsOneWidget);
    expect(find.text('저장'), findsOneWidget);
    expect(
      tester.widget<FilterChip>(find.widgetWithText(FilterChip, '일본')).selected,
      isTrue,
    );
    expect(find.textContaining('internal-sensitive-reason'), findsNothing);
  });

  for (final clearAll in [false, true]) {
    testWidgets('좋아요 ${clearAll ? '전체' : '개별'} 해제 실패 시 목록 복원과 안전한 안내', (
      tester,
    ) async {
      await tester.pumpWidget(
        MaterialApp(
          home: LikedFoodsScreen(
            foodRepository: _FailingRepository('remove'),
            authRepository: const MockAuthRepository(),
            userProfile: const UserProfile.signedIn(),
          ),
        ),
      );
      await tester.pumpAndSettle();
      if (clearAll) {
        await tester.tap(find.text('전체 삭제'));
        await tester.pumpAndSettle();
        await tester.tap(find.widgetWithText(FilledButton, '전체 삭제'));
      } else {
        await tester.drag(
          find.byType(Dismissible).first,
          const Offset(-800, 0),
        );
      }
      await tester.pumpAndSettle();
      expect(find.text('좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.'), findsOneWidget);
      expect(
        find.byKey(ValueKey('likedFood-${mockFoods.first.name}')),
        findsOneWidget,
      );
      expect(find.textContaining('internal-sensitive-reason'), findsNothing);
    });
  }

  testWidgets('좋아요 저장과 먹방 조회 오류 시 내부 정보 미노출', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: FoodDetailScreen(
          food: mockFoods.first,
          foodRepository: _FailingRepository('like-and-videos'),
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();
    expect(find.text('좋아요를 변경하지 못했어요. 잠시 후 다시 시도해 주세요.'), findsOneWidget);
    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();
    expect(find.text('먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'), findsOneWidget);
    expect(find.textContaining('internal-sensitive-reason'), findsNothing);
  });
}

class _FailingRepository extends TestFoodRepository {
  _FailingRepository(this.operation);

  final String operation;

  Never _fail() => throw StateError('internal-sensitive-reason');

  @override
  Future<FoodSearchOptions> getFoodSearchOptions() async =>
      operation == 'options' ? _fail() : await super.getFoodSearchOptions();

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async => _fail();

  @override
  Future<List<FoodItem>> getLikedFoods() async => operation == 'liked'
      ? _fail()
      : operation == 'remove'
      ? [mockFoods.first]
      : [];

  @override
  Future<RecommendationPreferences> getRecommendationPreferences() async =>
      operation == 'settings'
      ? _fail()
      : const RecommendationPreferences(
          cuisineTypes: [RecommendationOption(code: 'JP', name: '일본')],
          categories: [],
        );

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async =>
      operation == 'detail' ? _fail() : food;

  @override
  Future<void> addLikedFood(FoodItem food) async => _fail();

  @override
  Future<void> removeLikedFood(FoodItem food) async => _fail();

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) async => _fail();
}

class _FailingSaveAuthRepository extends MockAuthRepository {
  @override
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  ) async => throw StateError('internal-sensitive-reason');
}
