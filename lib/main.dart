import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import 'app/app_bootstrap.dart';
import 'app/global_error_handler.dart';
import 'services/advertising_identifier_service.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await configureGlobalErrorHandling();
  await MobileAds.instance.initialize();
  assert(() {
    unawaited(AdvertisingIdentifierService.logCurrentInfo());
    return true;
  }());
  await AppBootstrap().start();
}
