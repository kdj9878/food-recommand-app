import 'dart:io';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/foundation.dart';

import '../config/build_features.dart';
import '../firebase_options_dev.dart' as firebase_dev;
import '../firebase_options_prod.dart' as firebase_prod;

/// 예상하지 못한 프레임워크 및 비동기 오류를 전역 오류 경계로 전달합니다.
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
  await crashlytics.setCrashlyticsCollectionEnabled(true);
  await crashlytics.setCustomKey('environment', environment);

  FlutterError.onError = (details) {
    FlutterError.presentError(details);
    crashlytics.recordFlutterFatalError(details);
  };
  PlatformDispatcher.instance.onError = (error, stackTrace) {
    crashlytics.recordError(error, stackTrace, fatal: true);
    return true;
  };
}
