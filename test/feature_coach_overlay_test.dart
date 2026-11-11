import 'package:flutter/material.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/screens/profile_menu_screen.dart';
import 'package:recommend_food_app/widgets/feature_coach_overlay.dart';

void main() {
  for (final safeTop in [0.0, 62.0]) {
    for (final spotlight in [
      const Rect.fromLTWH(210, 76, 48, 48),
      const Rect.fromLTWH(210, 160, 48, 48),
      const Rect.fromLTWH(18, 118, 354, 78),
      const Rect.fromLTWH(330, 76, 48, 48),
      const Rect.fromLTWH(48, 140, 294, 600),
      const Rect.fromLTWH(48, 700, 294, 60),
    ]) {
      testWidgets('강조 영역 오른쪽에 건너뛰기 정렬: $safeTop, $spotlight', (tester) async {
        tester.view.physicalSize = const Size(390, 844);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);
        var skipCount = 0;

        await tester.pumpWidget(
          MaterialApp(
            home: MediaQuery(
              data: MediaQueryData(
                size: const Size(390, 844),
                padding: EdgeInsets.only(top: safeTop, bottom: 34),
              ),
              child: Material(
                child: FeatureCoachOverlay(
                  isVisible: true,
                  spotlightBuilder: (_) => spotlight,
                  spotlightPadding: 4,
                  message: '강조 영역 안내',
                  onSkip: () => skipCount += 1,
                  child: const SizedBox.expand(),
                ),
              ),
            ),
          ),
        );

        final skip = tester.getRect(find.widgetWithText(TextButton, '건너뛰기'));
        if (spotlight.bottom < 844 * 0.5) {
          expect(skip.top, spotlight.inflate(4).bottom + 12);
        } else {
          expect(skip.bottom, lessThan(spotlight.top));
        }
        expect(
          skip.right,
          spotlight.right + 4 <= 378 ? spotlight.right + 4 : 378,
        );
        expect(skip.overlaps(spotlight.inflate(4)), isFalse);
        await tester.tap(find.text('건너뛰기'));
        expect(skipCount, 1);
      });
    }
  }

  testWidgets('스포트라이트 밖의 터치를 차단', (tester) async {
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

    // 강조 사각 경계 안이지만 둥근 모서리 바깥인 영역도 차단
    await tester.tapAt(const Offset(101, 201));
    await tester.pump();
    expect(childTapCount, 0);

    await tester.tapAt(const Offset(150, 250));
    await tester.pump();
    expect(childTapCount, 1);
  });

  testWidgets('오버레이가 숨겨지면 터치를 전달', (tester) async {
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

  testWidgets('프로필 튜토리얼에서는 설정 메뉴만 선택 가능', (tester) async {
    var settingsTapCount = 0;
    var crashlyticsTapCount = 0;
    var releaseNotesTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ProfileMenuScreen(
            userProfile: const UserProfile.signedIn(),
            onSettingsPressed: () => settingsTapCount += 1,
            onReleaseNotesPressed: () => releaseNotesTapCount += 1,
            onCrashlyticsTestPressed: () => crashlyticsTapCount += 1,
            onLogoutPressed: () {},
            showSettingsTutorial: true,
          ),
        ),
      ),
    );
    await tester.pump();

    await tester.tap(find.text('Crashlytics 테스트'), warnIfMissed: false);
    await tester.tap(find.text('업데이트 내역'), warnIfMissed: false);
    await tester.pump();

    expect(crashlyticsTapCount, 0);
    expect(releaseNotesTapCount, 0);

    await tester.tap(find.text('설정'));
    await tester.pump();

    expect(settingsTapCount, 1);
    expect(find.text('설정 버튼을 눌러주세요'), findsNothing);
  });

  testWidgets('프로필 튜토리얼을 건너뛰면 설정을 한 번 열고 다시 표시하지 않음', (tester) async {
    var settingsTapCount = 0;

    await tester.pumpWidget(
      MaterialApp(
        home: ProfileMenuScreen(
          userProfile: const UserProfile.signedIn(),
          onSettingsPressed: () => settingsTapCount += 1,
          onReleaseNotesPressed: () {},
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
