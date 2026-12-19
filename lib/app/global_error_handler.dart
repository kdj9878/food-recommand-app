import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import '../config/build_features.dart';
import '../firebase_options_dev.dart' as firebase_dev;
import '../firebase_options_prod.dart' as firebase_prod;
import '../services/personal_data_processing_consent_service.dart';
import '../services/crash_diagnostics_consent_controller.dart';

/// Firebase Crashlytics SDK 호출을 동의 제어 경계로 연결.
class _FirebaseCrashDiagnosticsClient implements CrashDiagnosticsClient {
  /// [crashlytics] 인스턴스를 사용하는 SDK 클라이언트 생성.
  const _FirebaseCrashDiagnosticsClient(this.crashlytics);

  /// 연결된 Firebase Crashlytics 인스턴스.
  final FirebaseCrashlytics crashlytics;

  @override
  /// 기기에 남은 미전송 Crashlytics 보고서 삭제.
  Future<void> deleteUnsentReports() => crashlytics.deleteUnsentReports();

  @override
  Future<void> disableAutomaticCollection() =>
      crashlytics.setCrashlyticsCollectionEnabled(false);

  @override
  Future<bool> checkForUnsentReports() => crashlytics.checkForUnsentReports();

  @override
  Future<void> sendUnsentReports() => crashlytics.sendUnsentReports();
}

/// 예상하지 못한 프레임워크 및 비동기 오류를 전역 오류 경계로 전달.
Future<void> configureGlobalErrorHandling() async {
  FlutterError.onError = FlutterError.presentError;
  PlatformDispatcher.instance.onError = (error, stackTrace) {
    FlutterError.presentError(
      FlutterErrorDetails(
        exception: error,
        stack: stackTrace,
        library: 'application',
        context: ErrorDescription('while running an asynchronous operation'),
      ),
    );
    return true;
  };

  if (kIsWeb ||
      !const {
        TargetPlatform.iOS,
        TargetPlatform.android,
      }.contains(defaultTargetPlatform)) {
    return;
  }

  final usesDevelopmentFirebase = BuildFeatures.usesDevelopmentFirebase;
  final environment = usesDevelopmentFirebase ? 'dev' : 'prod';
  await Firebase.initializeApp(
    // Android는 빌드별 google-services.json의 네이티브 설정 재사용
    options: defaultTargetPlatform == TargetPlatform.android
        ? null
        : usesDevelopmentFirebase
        ? firebase_dev.DefaultFirebaseOptions.currentPlatform
        : firebase_prod.DefaultFirebaseOptions.currentPlatform,
  );
  final crashlytics = FirebaseCrashlytics.instance;
  final consentController = CrashDiagnosticsConsentController(
    _FirebaseCrashDiagnosticsClient(crashlytics),
    SharedPreferencesCrashDiagnosticsSessionStore(),
  );
  await consentController.initialize();
  await PersonalDataProcessingConsentService.instance
      .setCrashDiagnosticsHandler(consentController.apply);
  await crashlytics.setCustomKey('environment', environment);

  FlutterError.onError = (details) {
    FlutterError.presentError(details);
    if (PersonalDataProcessingConsentService.instance.crashDiagnosticsAllowed) {
      crashlytics.recordFlutterFatalError(details);
    }
  };
  PlatformDispatcher.instance.onError = (error, stackTrace) {
    if (PersonalDataProcessingConsentService.instance.crashDiagnosticsAllowed) {
      crashlytics.recordError(error, stackTrace, fatal: true);
    }
    return true;
  };
}

/// 복구 가능한 오류를 Crashlytics에 non-fatal로 기록.
Future<void> recordNonFatalError(
  Object error,
  StackTrace stackTrace, {
  String? reason,
}) async {
  if (kIsWeb ||
      !const {
        TargetPlatform.iOS,
        TargetPlatform.android,
      }.contains(defaultTargetPlatform) ||
      Firebase.apps.isEmpty ||
      !PersonalDataProcessingConsentService.instance.crashDiagnosticsAllowed) {
    return;
  }
  try {
    await FirebaseCrashlytics.instance.recordError(
      error,
      stackTrace,
      reason: reason,
      fatal: false,
    );
  } on FirebaseException {
    // 오류 보고 실패가 앱의 복구 화면 표시를 방해하지 않도록 무시
  } on PlatformException {
    // 오류 보고 실패가 앱의 복구 화면 표시를 방해하지 않도록 무시
  }
}
