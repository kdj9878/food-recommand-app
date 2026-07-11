import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import 'app/recommend_food_app.dart';
import 'config/app_env.dart';
import 'config/api_config.dart';
import 'repositories/api_auth_repository.dart';
import 'repositories/api_food_repository.dart';
import 'repositories/auth_session_store.dart';
import 'repositories/authenticated_request_executor.dart';
import 'repositories/google_sign_in_authenticator.dart';
import 'services/advertising_identifier_service.dart';
import 'models/user_profile.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await MobileAds.instance.initialize();
  assert(() {
    unawaited(AdvertisingIdentifierService.logCurrentInfo());
    return true;
  }());
  final env = await AppEnv.load();
  final apiConfig = ApiConfig(baseUrl: env.apiBaseUrl);
  final sessionStore = SecureAuthSessionStore();
  final authenticatedRequestExecutor = AuthenticatedRequestExecutor(
    apiConfig: apiConfig,
    sessionStore: sessionStore,
  );
  final deviceId = await sessionStore.getOrCreateDeviceId();
  final authRepository = ApiAuthRepository(
    apiConfig: apiConfig,
    sessionStore: sessionStore,
    authenticatedRequestExecutor: authenticatedRequestExecutor,
    deviceId: deviceId,
    platform: Platform.operatingSystem,
    authenticator: GoogleSignInAuthenticator(
      clientId: env.googleClientId,
      serverClientId: env.googleServerClientId,
    ),
  );
  final restoredProfile = await authRepository.restoreSession();
  await SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
  runApp(
    RecommendFoodApp(
      foodRepository: ApiFoodRepository(
        apiConfig: apiConfig,
        sessionStore: sessionStore,
        authenticatedRequestExecutor: authenticatedRequestExecutor,
      ),
      authRepository: authRepository,
      userProfile: restoredProfile ?? const UserProfile.guest(),
    ),
  );
}
