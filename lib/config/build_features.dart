import 'package:flutter/foundation.dart';

import 'api_config.dart';

/// 컴파일 시점에 결정되는 선택적 앱 기능.
abstract final class BuildFeatures {
  /// Crashlytics 강제 충돌 테스트 기능을 활성화.
  static const crashlyticsTestEnabled = bool.fromEnvironment(
    'ENABLE_CRASHLYTICS_TEST',
  );

  /// 운영 환경을 유지한 내부 전용 TestFlight 충돌 메뉴 활성화
  ///
  /// 일반 출시 빌드에서는 미지정. 내부 배포 제한은 Xcode export 설정으로 별도 적용
  static const internalCrashTestEnabled = bool.fromEnvironment(
    'ENABLE_INTERNAL_CRASH_TEST',
  );

  /// 명시적인 수동 확인 후 충돌시킬 테스트 메뉴 표시 여부
  static bool showCrashTestMenu({
    bool debugMode = kDebugMode,
    bool developmentTest = crashlyticsTestEnabled,
    bool internalTest = internalCrashTestEnabled,
  }) => debugMode || developmentTest || internalTest;

  /// 개발 환경 전환과 운영 내부 테스트 옵션의 동시 사용 차단
  ///
  /// 혼합 설정은 [AppConfigurationException]. Firebase 초기화 전에 호출 필요
  static void validate({
    bool developmentTest = crashlyticsTestEnabled,
    bool internalTest = internalCrashTestEnabled,
  }) {
    if (developmentTest && internalTest) {
      throw const AppConfigurationException(
        'Development and internal production crash tests cannot be enabled together.',
      );
    }
  }

  /// 개발 Firebase 프로젝트를 사용해야 하는 빌드인지 여부.
  static const usesDevelopmentFirebase = kDebugMode || crashlyticsTestEnabled;
}
