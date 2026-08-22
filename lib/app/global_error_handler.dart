import 'dart:io';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import '../config/build_features.dart';
import '../firebase_options_dev.dart' as firebase_dev;
import '../firebase_options_prod.dart' as firebase_prod;
import '../services/personal_data_processing_consent_service.dart';

/// 오류·진단 동의 변경에 필요한 Crashlytics SDK 경계.
abstract interface class CrashDiagnosticsClient {
  /// 미전송 상태로 기기에 보관된 오류 보고서 삭제.
  Future<void> deleteUnsentReports();

  /// Crashlytics 자동 수집 허용 상태 변경.
  Future<void> setCollectionEnabled(bool enabled);
}

/// 동의 상태에 맞춰 Crashlytics 수집과 미전송 보고서 정리 순서를 제어.
class CrashDiagnosticsConsentController {
  /// [client]를 사용하는 오류·진단 동의 제어기 생성.
  const CrashDiagnosticsConsentController(this.client);

  /// Crashlytics SDK에 적용할 클라이언트.
  final CrashDiagnosticsClient client;

  /// [enabled] 상태에 맞춰 수집 설정과 기존 보고서 정리.
  Future<void> apply(bool enabled) async {
    if (enabled) {
      // 미동의 기간에 기기에 보관된 보고서의 사후 전송 방지
      await client.deleteUnsentReports();
      await client.setCollectionEnabled(true);
      return;
    }
    await client.setCollectionEnabled(false);
    // 철회 전에 생성됐지만 아직 전송되지 않은 보고서 폐기
    await client.deleteUnsentReports();
  }
}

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
  /// Crashlytics 자동 수집 허용 상태 변경.
  Future<void> setCollectionEnabled(bool enabled) =>
      crashlytics.setCrashlyticsCollectionEnabled(enabled);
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

  if (!Platform.isIOS) {
    return;
  }

  final usesDevelopmentFirebase = BuildFeatures.usesDevelopmentFirebase;
  final environment = usesDevelopmentFirebase ? 'dev' : 'prod';
  await Firebase.initializeApp(
    options: usesDevelopmentFirebase
        ? firebase_dev.DefaultFirebaseOptions.ios
        : firebase_prod.DefaultFirebaseOptions.ios,
  );
  final crashlytics = FirebaseCrashlytics.instance;
  final consentController = CrashDiagnosticsConsentController(
    _FirebaseCrashDiagnosticsClient(crashlytics),
  );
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
  if (!Platform.isIOS ||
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
