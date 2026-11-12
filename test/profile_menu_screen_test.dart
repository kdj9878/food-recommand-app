import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/screens/profile_menu_screen.dart';
import 'package:recommend_food_app/widgets/auth_action_button.dart';
import 'package:recommend_food_app/widgets/recommendation_header.dart';

void main() {
  testWidgets('로그인 상태와 튜토리얼 입력이 바뀌면 메뉴와 안내 갱신', (tester) async {
    var settings = 0;
    Widget menu({required bool loggedIn, required bool tutorial}) =>
        MaterialApp(
          home: ProfileMenuScreen(
            userProfile: UserProfile(isLoggedIn: loggedIn),
            onSettingsPressed: () => settings++,
            onLogoutPressed: () {},
            onReleaseNotesPressed: () {},
            showSettingsTutorial: tutorial,
          ),
        );
    await tester.pumpWidget(menu(loggedIn: false, tutorial: false));
    await tester.pumpWidget(menu(loggedIn: true, tutorial: false));
    await tester.pumpAndSettle();
    expect(find.text('설정'), findsOneWidget);
    expect(find.text('로그인'), findsNothing);
    await tester.pumpWidget(menu(loggedIn: true, tutorial: true));
    await tester.pumpAndSettle();
    expect(find.text('설정 버튼을 눌러주세요'), findsOneWidget);
    await tester.tap(find.text('설정'));
    await tester.pumpAndSettle();
    expect(settings, 1);
    await tester.pumpWidget(menu(loggedIn: false, tutorial: false));
    await tester.pumpAndSettle();
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
    expect(find.text('설정'), findsNothing);
    expect(find.text('로그인'), findsNothing);
  });

  testWidgets('비로그인 메뉴는 로그인 항목 없이 업데이트 조회 제공', (tester) async {
    var updates = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: ProfileMenuScreen(
          userProfile: const UserProfile.guest(),
          onSettingsPressed: () => fail('게스트 설정 접근'),
          onLogoutPressed: () => fail('게스트 로그아웃 접근'),
          onReleaseNotesPressed: () => updates++,
          showSettingsTutorial: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('설정'), findsNothing);
    expect(find.text('로그아웃'), findsNothing);
    expect(find.text('로그인'), findsNothing);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
    await tester.tap(find.text('업데이트 내역'));
    expect(updates, 1);
  });

  testWidgets('상단 게스트 로그인과 메뉴 버튼은 각 동작을 한 번 호출', (tester) async {
    var logins = 0;
    var menus = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AuthActionButton(
            userProfile: const UserProfile.guest(),
            onLoginPressed: () => logins++,
            onProfilePressed: () => menus++,
          ),
        ),
      ),
    );
    await tester.tap(find.text('로그인'));
    expect(logins, 1);
    expect(menus, 0);
    await tester.tap(find.byTooltip('메뉴'));
    expect(logins, 1);
    expect(menus, 1);
  });

  for (final loggedIn in [false, true]) {
    testWidgets('좁은 화면과 큰 글자에서 상단 버튼 접근: 로그인=$loggedIn', (tester) async {
      tester.view.physicalSize = const Size(320, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      var menus = 0;
      await tester.pumpWidget(
        MaterialApp(
          builder: (context, child) => MediaQuery(
            data: MediaQuery.of(
              context,
            ).copyWith(textScaler: const TextScaler.linear(2)),
            child: child!,
          ),
          home: Scaffold(
            body: Padding(
              padding: const EdgeInsets.all(25),
              child: RecommendationHeader(
                userProfile: UserProfile(isLoggedIn: loggedIn),
                onLikedFoodsPressed: () {},
                onSearchPressed: () {},
                onLoginPressed: () {},
                onProfilePressed: () => menus++,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      await tester.tap(find.byTooltip(loggedIn ? '프로필 메뉴' : '메뉴'));
      expect(menus, 1);
    });
  }
}
