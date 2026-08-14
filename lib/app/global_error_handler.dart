import 'dart:io';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import '../config/build_features.dart';
import '../firebase_options_dev.dart' as firebase_dev;
import '../firebase_options_prod.dart' as firebase_prod;
import '../services/personal_data_processing_consent_service.dart';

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
  await PersonalDataProcessingConsentService.instance
      .setCrashDiagnosticsHandler((enabled) async {
        if (enabled) {
          // 미동의 기간에 기기에 보관된 보고서의 사후 전송 방지
          await crashlytics.deleteUnsentReports();
          await crashlytics.setCrashlyticsCollectionEnabled(true);
          return;
        }
        await crashlytics.setCrashlyticsCollectionEnabled(false);
        // 철회 전에 생성됐지만 아직 전송되지 않은 보고서 폐기
        await crashlytics.deleteUnsentReports();
      });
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
