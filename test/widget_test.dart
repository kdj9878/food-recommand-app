import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/repositories/mock_settings_repository.dart';
import 'package:recommend_food_app/widgets/auth_action_button.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

void main() {
  testWidgets('shows recommended food and opens detail tabs', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.text('오늘 뭐 먹지'), findsOneWidget);
    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('왼쪽으로 스와이프'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('사용자 레시피'), findsNothing);
    expect(find.text('AI 레시피'), findsOneWidget);

    await tester.tap(find.text('AI 레시피'));
    await tester.pumpAndSettle();

    expect(find.text('김치찌개 조리 과정'), findsOneWidget);
  });

  testWidgets('shows google login modal when guest taps food like button', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('음식 좋아요'));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsOneWidget);
    expect(find.text('Google로 로그인'), findsOneWidget);
  });

  testWidgets('shows backend sort options on video tab', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();

    expect(find.text('최신순'), findsOneWidget);
    expect(find.text('추천순'), findsOneWidget);
    expect(find.text('조회수순'), findsOneWidget);

    await tester.tap(find.text('추천순'));
    await tester.pumpAndSettle();

    expect(find.text('두부 한 모 김치찌개와 계란말이 먹방'), findsOneWidget);
  });

  testWidgets('loads more mukbang videos when scrolled to the bottom', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('먹방 영상'));
    await tester.pumpAndSettle();

    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('두부 한 모 김치찌개와 계란말이 먹방'), findsOneWidget);
  });

  testWidgets('shows login button when user is signed out', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.text('로그인'), findsOneWidget);
    expect(find.byIcon(Icons.person_rounded), findsNothing);
  });

  testWidgets('login button temporarily switches to signed in state', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();

    expect(find.text('로그인'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
  });

  testWidgets('shows default profile icon when signed in', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AuthActionButton(
            userProfile: const UserProfile.signedIn(),
            onLoginPressed: () {},
            onProfilePressed: () {},
          ),
        ),
      ),
    );

    expect(find.text('로그인'), findsNothing);
    expect(find.byIcon(Icons.person_rounded), findsOneWidget);
  });

  testWidgets('shows profile menu when profile icon is tapped', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();

    expect(find.text('회원 이름'), findsOneWidget);
    expect(find.text('좋아요 한 음식'), findsOneWidget);
    expect(find.text('설정'), findsOneWidget);
    expect(find.text('버그 리포트'), findsOneWidget);
    expect(find.text('로그아웃'), findsOneWidget);
  });

  testWidgets('opens settings screen from profile menu', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();

    expect(find.text('프로필 변경'), findsOneWidget);
    expect(find.text('추천받을 음식의 나라'), findsOneWidget);
    expect(find.text('한식'), findsOneWidget);
    expect(find.text('동남아식'), findsOneWidget);
    expect(find.text('추천받을 음식의 카테고리'), findsOneWidget);
    expect(find.text('국물'), findsOneWidget);
    expect(find.text('밥/덮밥'), findsOneWidget);
    expect(find.text('회원 탈퇴'), findsOneWidget);
  });

  testWidgets('opens liked foods screen and removes liked foods', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('좋아요 한 음식'));
    await tester.pumpAndSettle();

    expect(find.text('전체 삭제'), findsOneWidget);
    expect(find.byKey(const ValueKey('likedFoodList')), findsOneWidget);
    expect(find.text('김치찌개'), findsOneWidget);

    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('연어덮밥'), findsOneWidget);

    await tester.drag(
      find.byKey(const ValueKey('likedFood-김치찌개')),
      const Offset(-500, 0),
    );
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsNothing);
    expect(find.text('마라탕'), findsOneWidget);

    await tester.drag(
      find.byKey(const ValueKey('likedFoodList')),
      const Offset(0, -500),
    );
    await tester.pump(const Duration(milliseconds: 300));
    await tester.pumpAndSettle();

    expect(find.text('돈카츠'), findsOneWidget);

    await tester.tap(find.text('전체 삭제'));
    await tester.pumpAndSettle();

    expect(find.text('정말로 삭제하시겠습니까?'), findsOneWidget);

    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식이 없습니다.'), findsNothing);

    await tester.tap(find.text('전체 삭제'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, '전체 삭제'));
    await tester.pumpAndSettle();

    expect(find.text('좋아요 한 음식이 없습니다.'), findsOneWidget);
  });

  testWidgets('opens bug report screen from profile menu', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('버그 리포트'));
    await tester.pumpAndSettle();

    expect(find.text('버그 리포트'), findsOneWidget);
    expect(find.text('기종'), findsOneWidget);
    expect(find.text('이슈 발생 일시'), findsOneWidget);
    expect(find.text('이슈 내용'), findsOneWidget);
    expect(find.text('재현 방법'), findsOneWidget);

    final deviceField = find.byKey(const ValueKey('bugReportDeviceField'));
    final occurredAtField = find.byKey(
      const ValueKey('bugReportOccurredAtField'),
    );
    final issueField = find.byKey(const ValueKey('bugReportIssueField'));
    final reproductionField = find.byKey(
      const ValueKey('bugReportReproductionField'),
    );

    await tester.enterText(deviceField, 'iPhone 16e');
    await tester.enterText(occurredAtField, '2026-06-25 14:30');
    await tester.ensureVisible(issueField);
    await tester.enterText(issueField, '추천 카드가 멈춥니다.');
    await tester.drag(find.byType(ListView).last, const Offset(0, -500));
    await tester.pumpAndSettle();
    await tester.enterText(reproductionField, '음식 카드를 여러 번 스와이프합니다.');
    await tester.ensureVisible(find.text('제출'));
    await tester.tap(find.text('제출'));
    await tester.pump();

    expect(find.byType(AlertDialog), findsOneWidget);
    expect(find.text('소중한 제보 감사합니다. 🙇'), findsOneWidget);

    await tester.pump(const Duration(seconds: 1));
    await tester.pumpAndSettle();

    expect(find.text('오늘 뭐 먹지'), findsOneWidget);
  });

  testWidgets('opens profile edit screen from settings', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('프로필 변경'));
    await tester.pumpAndSettle();

    expect(find.text('프로필 이미지'), findsNothing);
    expect(find.text('이미지 변경'), findsNothing);
    expect(find.text('기본 이미지로 변경'), findsNothing);
    expect(find.text('회원 이름'), findsWidgets);
    expect(find.text('회원 성별'), findsOneWidget);
    expect(find.text('남'), findsOneWidget);
    expect(find.text('여'), findsOneWidget);
    expect(find.text('출생 연도'), findsOneWidget);
    expect(find.text('출생 연도를 선택해 주세요'), findsOneWidget);
    expect(find.text('선택 입력'), findsNWidgets(2));
  });

  testWidgets('shows birth year options directly under the profile field', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.text('로그인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('프로필 메뉴'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('프로필 변경'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('출생 연도를 선택해 주세요'));
    await tester.pumpAndSettle();

    expect(find.text('미선택'), findsOneWidget);
    expect(find.text('${DateTime.now().year}년'), findsOneWidget);
  });

  testWidgets('left swipe moves next and right swipe moves previous', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('김치찌개'), findsOneWidget);
  });

  testWidgets('recommendations are limited to 10 and reset at both edges', (
    tester,
  ) async {
    final foodRepository = _CountingFoodRepository();

    await tester.pumpWidget(
      RecommendFoodApp(
        foodRepository: foodRepository,
        settingsRepository: const MockSettingsRepository(),
      ),
    );

    expect(foodRepository.callCount, 1);
    expect(find.text('테스트 음식 1'), findsOneWidget);
    expect(find.text('왼쪽으로 스와이프'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(320, 0), 1200);
    await tester.pump();

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 2);
    expect(find.text('테스트 음식 1'), findsOneWidget);

    for (var index = 0; index < 9; index++) {
      await tester.fling(
        find.byType(FoodHeroCard),
        const Offset(-320, 0),
        1200,
      );
      await tester.pumpAndSettle();
    }

    expect(find.text('테스트 음식 10'), findsOneWidget);
    expect(find.text('테스트 음식 11'), findsNothing);
    expect(find.text('왼쪽으로 스와이프 해서 리스트를 초기화'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pump();

    expect(find.text('추천 리스트를 다시 불러오는 중'), findsOneWidget);

    await tester.pumpAndSettle();

    expect(foodRepository.callCount, 3);
    expect(find.text('테스트 음식 1'), findsOneWidget);
    expect(find.text('왼쪽으로 스와이프'), findsOneWidget);
  });
}

class _CountingFoodRepository implements FoodRepository {
  int callCount = 0;

  @override
  List<FoodItem> getRecommendedFoods() {
    callCount += 1;
    return List.generate(12, (index) {
      final number = index + 1;
      return FoodItem(
        id: '$number',
        name: '테스트 음식 $number',
        category: '테스트 카테고리',
        shortDescription: '테스트 설명 $number',
        description: '테스트 상세 설명 $number',
        imageUrl: 'https://example.com/food-$number.jpg',
        tags: const ['테스트'],
        videos: const [],
        recipeSteps: const ['테스트 조리 과정'],
      );
    });
  }

  @override
  List<MukbangVideo> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) => food.videos;
}
