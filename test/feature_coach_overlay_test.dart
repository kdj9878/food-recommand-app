import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/screens/profile_menu_screen.dart';
import 'package:recommend_food_app/widgets/feature_coach_overlay.dart';

void main() {
  testWidgets('blocks touches outside the spotlight', (tester) async {
    var childTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: FeatureCoachOverlay(
            isVisible: true,
            spotlightBuilder: (_) => const Rect.fromLTWH(100, 200, 100, 100),
            spotlightPadding: 0,
            message: '강조 영역을 눌러주세요',
            onSkip: () {},
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: () => childTapCount += 1,
              child: const SizedBox.expand(),
            ),
          ),
        ),
      ),
    );

    await tester.tapAt(const Offset(20, 400));
    await tester.pump();
    expect(childTapCount, 0);

    // 강조 사각 경계 안이지만 둥근 모서리 바깥인 영역도 차단합니다.
    await tester.tapAt(const Offset(101, 201));
    await tester.pump();
    expect(childTapCount, 0);

    await tester.tapAt(const Offset(150, 250));
    await tester.pump();
    expect(childTapCount, 1);
  });

  testWidgets('passes touches through when the overlay is hidden', (
    tester,
  ) async {
    var childTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: FeatureCoachOverlay(
            isVisible: false,
            spotlightBuilder: (_) => const Rect.fromLTWH(100, 200, 100, 100),
            message: '표시되지 않는 안내',
            onSkip: () {},
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTap: () => childTapCount += 1,
              child: const SizedBox.expand(),
            ),
          ),
        ),
      ),
    );

    await tester.tapAt(const Offset(20, 400));
    await tester.pump();

    expect(childTapCount, 1);
    expect(find.text('표시되지 않는 안내'), findsNothing);
    expect(find.text('건너뛰기'), findsNothing);
    expect(find.byKey(const ValueKey('featureCoachSpotlight')), findsNothing);
  });

  testWidgets('profile tutorial only allows the settings menu', (tester) async {
    var likedFoodsTapCount = 0;
    var settingsTapCount = 0;
    var crashlyticsTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ProfileMenuScreen(
            userProfile: const UserProfile.signedIn(name: '강동준'),
            onLikedFoodsPressed: () => likedFoodsTapCount += 1,
            onSettingsPressed: () => settingsTapCount += 1,
            onCrashlyticsTestPressed: () => crashlyticsTapCount += 1,
            onLogoutPressed: () {},
            showSettingsTutorial: true,
          ),
        ),
      ),
    );
    await tester.pump();

    await tester.tap(find.text('좋아요 한 음식'), warnIfMissed: false);
    await tester.tap(find.text('Crashlytics 테스트'), warnIfMissed: false);
    await tester.pump();

    expect(likedFoodsTapCount, 0);
    expect(crashlyticsTapCount, 0);

    await tester.tap(find.text('설정'));
    await tester.pump();

    expect(settingsTapCount, 1);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
  });

  testWidgets('profile tutorial skip opens settings once and stays hidden', (
    tester,
  ) async {
    var settingsTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: ProfileMenuScreen(
          userProfile: const UserProfile.signedIn(name: '강동준'),
          onLikedFoodsPressed: () {},
          onSettingsPressed: () => settingsTapCount += 1,
          onLogoutPressed: () {},
          showSettingsTutorial: true,
        ),
      ),
    );
    await tester.pump();

    await tester.tap(find.text('건너뛰기'));
    await tester.pump();

    expect(settingsTapCount, 1);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
    expect(find.text('건너뛰기'), findsNothing);
  });
}
