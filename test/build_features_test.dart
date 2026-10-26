import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/build_features.dart';

void main() {
  test('내부용 옵션은 Firebase 환경 선택과 독립', () {
    expect(
      BuildFeatures.usesDevelopmentFirebase,
      kDebugMode || BuildFeatures.crashlyticsTestEnabled,
    );
    expect(
      BuildFeatures.showCrashTestMenu(),
      kDebugMode ||
          BuildFeatures.crashlyticsTestEnabled ||
          BuildFeatures.internalCrashTestEnabled,
    );
  });

  test('일반 Release는 메뉴 숨김, 내부 Release와 개발 테스트는 표시', () {
    expect(
      BuildFeatures.showCrashTestMenu(
        debugMode: false,
        developmentTest: false,
        internalTest: false,
      ),
      false,
    );
    expect(
      BuildFeatures.showCrashTestMenu(
        debugMode: false,
        developmentTest: false,
        internalTest: true,
      ),
      true,
    );
    expect(
      BuildFeatures.showCrashTestMenu(
        debugMode: false,
        developmentTest: true,
        internalTest: false,
      ),
      true,
    );
    expect(
      BuildFeatures.showCrashTestMenu(
        debugMode: true,
        developmentTest: false,
        internalTest: false,
      ),
      true,
    );
  });

  test('개발·운영 내부 테스트 혼합만 차단', () {
    for (final flags in [(false, false), (true, false), (false, true)]) {
      expect(
        () => BuildFeatures.validate(
          developmentTest: flags.$1,
          internalTest: flags.$2,
        ),
        returnsNormally,
      );
    }
    expect(
      () => BuildFeatures.validate(developmentTest: true, internalTest: true),
      throwsA(isA<AppConfigurationException>()),
    );
  });
}
