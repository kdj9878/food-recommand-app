import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_core_platform_interface/test.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'package:recommend_food_app/app/global_error_handler.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';
import 'package:recommend_food_app/services/crash_diagnostics_consent_controller.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('plugins.flutter.io/firebase_crashlytics');
  final calls = <MethodCall>[];
  final consent = PersonalDataProcessingConsentService.instance;
  var rejectReport = false;
  var hasUnsentReports = false;

  setUp(() {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
    calls.clear();
    rejectReport = false;
    hasUnsentReports = false;
    final previousFlutterHandler = FlutterError.onError;
    final previousPlatformHandler = PlatformDispatcher.instance.onError;
    addTearDown(() {
      FlutterError.onError = previousFlutterHandler;
      PlatformDispatcher.instance.onError = previousPlatformHandler;
      debugDefaultTargetPlatformOverride = null;
    });
    TestFirebaseCoreHostApi.setUp(_FirebaseCore());
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, (call) async {
          calls.add(call);
          switch (call.method) {
            case 'Crashlytics#setCrashlyticsCollectionEnabled':
              return {'isCrashlyticsCollectionEnabled': false};
            case 'Crashlytics#checkForUnsentReports':
              return {'unsentReports': hasUnsentReports};
            case 'Crashlytics#recordError':
              if (rejectReport) throw PlatformException(code: 'unavailable');
              return null;
            default:
              return null;
          }
        });
  });

  tearDown(() async {
    await consent.setCrashDiagnosticsHandler((_) async {});
    await consent.reset();
  });

  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    test('$platform 네이티브 설정 사용, 동의 후 진단 기록과 철회 즉시 차단', () async {
      debugDefaultTargetPlatformOverride = platform;
      await configureGlobalErrorHandling();
      expect(Firebase.app().options.apiKey, 'native-test-key');
      expect(calls.first.method, 'Crashlytics#setCrashlyticsCollectionEnabled');
      expect(calls.first.arguments, {'enabled': false});

      await recordNonFatalError(
        StateError('before-consent'),
        StackTrace.current,
      );
      expect(
        PlatformDispatcher.instance.onError!(
          StateError('before-consent'),
          StackTrace.current,
        ),
        true,
      );
      expect(
        calls.where((c) => c.method == 'Crashlytics#recordError'),
        isEmpty,
      );

      await consent.applyDecision(ConsentType.crashDiagnostics, true);
      await recordNonFatalError(StateError('consented'), StackTrace.current);
      expect(
        calls.where((c) => c.method == 'Crashlytics#recordError'),
        hasLength(1),
      );
      expect(calls.last.arguments['fatal'], false);
      PlatformDispatcher.instance.onError!(
        StateError('consented-fatal'),
        StackTrace.current,
      );
      await Future<void>.delayed(Duration.zero);
      expect(calls.last.method, 'Crashlytics#recordError');
      expect(calls.last.arguments['fatal'], true);
      expect(
        calls.any((c) => c.method == 'Crashlytics#sendUnsentReports'),
        false,
      );
      expect(
        calls
            .where(
              (c) => c.method == 'Crashlytics#setCrashlyticsCollectionEnabled',
            )
            .every((c) => c.arguments['enabled'] == false),
        true,
      );

      rejectReport = true;
      await recordNonFatalError(
        StateError('sdk-unavailable'),
        StackTrace.current,
      );
      await consent.applyDecision(ConsentType.crashDiagnostics, false);
      calls.clear();
      await recordNonFatalError(StateError('revoked'), StackTrace.current);
      expect(calls, isEmpty);
    });
  }

  for (final eligible in [false, true]) {
    test('Android 이전 보고서는 이전·현재 동의가 유지된 경우에만 전송: $eligible', () async {
      debugDefaultTargetPlatformOverride = TargetPlatform.android;
      hasUnsentReports = true;
      await SharedPreferencesCrashDiagnosticsSessionStore()
          .writeEligibleSession(eligible);
      await configureGlobalErrorHandling();
      expect(
        calls.any((c) => c.method == 'Crashlytics#sendUnsentReports'),
        false,
      );
      await consent.applyDecision(ConsentType.crashDiagnostics, true);
      expect(
        calls.any((c) => c.method == 'Crashlytics#sendUnsentReports'),
        eligible,
      );
      expect(
        calls.any((c) => c.method == 'Crashlytics#deleteUnsentReports'),
        !eligible,
      );
    });
  }

  test('지원하지 않는 플랫폼은 Firebase 초기화와 진단 기록 생략', () async {
    debugDefaultTargetPlatformOverride = TargetPlatform.linux;
    await configureGlobalErrorHandling();
    await recordNonFatalError(StateError('desktop'), StackTrace.current);
    expect(calls, isEmpty);
  });
}

class _FirebaseCore extends MockFirebaseApp {
  @override
  Future<List<CoreInitializeResponse>> initializeCore() async => [
    CoreInitializeResponse(
      name: '[DEFAULT]',
      options: CoreFirebaseOptions(
        apiKey: 'native-test-key',
        appId: 'native-test-app',
        messagingSenderId: 'test-sender',
        projectId: 'native-test-project',
      ),
      pluginConstants: {
        'plugins.flutter.io/firebase_crashlytics': {
          'isCrashlyticsCollectionEnabled': false,
        },
      },
    ),
  ];

  @override
  Future<CoreInitializeResponse> initializeApp(
    String appName,
    CoreFirebaseOptions initializeAppRequest,
  ) async => CoreInitializeResponse(
    name: appName,
    options: initializeAppRequest,
    pluginConstants: {
      'plugins.flutter.io/firebase_crashlytics': {
        'isCrashlyticsCollectionEnabled': false,
      },
    },
  );
}
