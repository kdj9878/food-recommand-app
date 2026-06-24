import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:recommend_food_app/app/recommend_food_app.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/widgets/auth_action_button.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';

void main() {
  testWidgets('shows recommended food and opens detail tabs', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    expect(find.text('오늘 뭐 먹지'), findsOneWidget);
    expect(find.text('김치찌개'), findsOneWidget);
    expect(find.text('좌우로 스와이프'), findsOneWidget);

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();

    expect(find.text('설명'), findsOneWidget);
    expect(find.text('먹방 영상'), findsOneWidget);
    expect(find.text('사용자 레시피'), findsOneWidget);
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

  testWidgets('shows user recipes tab with recipe cards', (tester) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.tap(find.byType(FoodHeroCard));
    await tester.pumpAndSettle();
    await tester.tap(find.text('사용자 레시피'));
    await tester.pumpAndSettle();

    expect(find.text('10분 완성 자취생 김치찌개'), findsOneWidget);
    expect(find.text('집밥러버 · 3일 전'), findsOneWidget);
    expect(find.text('추천 824 · 조회수 1.9만'), findsOneWidget);
    expect(find.text('레시피 게시'), findsOneWidget);
  });

  testWidgets('shows backend sort options on video and user recipe tabs', (
    tester,
  ) async {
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

    expect(find.text('돼지고기 듬뿍 김치찌개 먹방'), findsOneWidget);

    await tester.tap(find.text('사용자 레시피'));
    await tester.pumpAndSettle();

    expect(find.text('최신순'), findsOneWidget);
    expect(find.text('추천순'), findsOneWidget);
    expect(find.text('조회수순'), findsOneWidget);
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

  testWidgets('shows default profile image when signed in user has no image', (
    tester,
  ) async {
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

  testWidgets('shows profile menu when profile image is tapped', (
    tester,
  ) async {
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

    expect(find.text('프로필 이미지'), findsOneWidget);
    expect(find.text('이미지 변경'), findsOneWidget);
    expect(find.text('기본 이미지로 변경'), findsOneWidget);
    expect(find.text('회원 이름'), findsWidgets);
    expect(find.text('회원 성별'), findsOneWidget);
    expect(find.text('남'), findsOneWidget);
    expect(find.text('여'), findsOneWidget);
    expect(find.text('출생 연도'), findsOneWidget);
    expect(find.text('출생 연도를 선택해 주세요'), findsOneWidget);
    expect(find.text('선택 입력'), findsNWidgets(3));
  });

  testWidgets('can temporarily change profile image from profile edit screen', (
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
    await tester.tap(find.text('이미지 변경'));
    await tester.pumpAndSettle();

    final clearButton = tester.widget<OutlinedButton>(
      find.widgetWithText(OutlinedButton, '기본 이미지로 변경'),
    );

    expect(clearButton.onPressed, isNotNull);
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

  testWidgets('swiping either direction changes the recommendation', (
    tester,
  ) async {
    await tester.pumpWidget(const RecommendFoodApp());

    await tester.fling(find.byType(FoodHeroCard), const Offset(-320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('마라탕'), findsOneWidget);

    await tester.fling(find.byType(FoodHeroCard), const Offset(320, 0), 1200);
    await tester.pumpAndSettle();

    expect(find.text('연어덮밥'), findsOneWidget);
  });
}
