import 'package:flutter/foundation.dart';

/// 컴파일 시점에 결정되는 선택적 앱 기능입니다.
abstract final class BuildFeatures {
  /// Crashlytics 강제 충돌 테스트 기능을 활성화합니다.
  static const crashlyticsTestEnabled = bool.fromEnvironment(
    'ENABLE_CRASHLYTICS_TEST',
  );

  /// 개발 Firebase 프로젝트를 사용해야 하는 빌드인지 여부입니다.
  static const usesDevelopmentFirebase = kDebugMode || crashlyticsTestEnabled;
}
