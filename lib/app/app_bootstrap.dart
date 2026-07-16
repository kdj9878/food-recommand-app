import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../config/api_config.dart';
import '../config/app_env.dart';
import '../models/user_profile.dart';
import '../repositories/api_auth_repository.dart';
import '../repositories/api_food_repository.dart';
import '../repositories/auth_repository.dart';
import '../repositories/auth_session_store.dart';
import '../repositories/auth_token_refresh_service.dart';
import '../repositories/authenticated_request_executor.dart';
import '../repositories/google_sign_in_authenticator.dart';
import '../screens/app_configuration_failure_screen.dart';
import '../screens/session_restore_failure_screen.dart';
import 'recommend_food_app.dart';
import 'global_error_handler.dart';

class AppBootstrap {
  Future<void> start() async {
    try {
      await _start();
    } on SessionRestoreException catch (exception) {
      _showFailure(exception.message);
    } on DeviceIdStorageException catch (exception) {
      await recordNonFatalError(
        exception.cause,
        exception.stackTrace,
        reason: 'Failed to persist the authentication device ID.',
      );
      _showFailure('기기 인증 정보를 안전하게 저장할 수 없습니다. 다시 시도해 주세요.');
    } on AppConfigurationException {
      _showConfigurationFailure();
    }
  }

  Future<void> _start() async {
    final env = await AppEnv.load();
    final apiConfig = ApiConfig(baseUrl: env.apiBaseUrl);
    apiConfig.validate();
    final sessionStore = SecureAuthSessionStore();
    final tokenRefresher = AuthTokenRefreshService(
      apiConfig: apiConfig,
      sessionStore: sessionStore,
    );
    final requestExecutor = AuthenticatedRequestExecutor(
      sessionStore: sessionStore,
      tokenRefresher: tokenRefresher,
    );
    final authRepository = ApiAuthRepository(
      apiConfig: apiConfig,
      sessionStore: sessionStore,
      tokenRefresher: tokenRefresher,
      deviceId: await sessionStore.getOrCreateDeviceId(),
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
          authenticatedRequestExecutor: requestExecutor,
        ),
        authRepository: authRepository,
        userProfile: restoredProfile ?? const UserProfile.guest(),
      ),
    );
  }

  void _showFailure(String message) {
    runApp(
      MaterialApp(
        home: SessionRestoreFailureScreen(message: message, onRetry: start),
      ),
    );
  }

  void _showConfigurationFailure() {
    runApp(
      const MaterialApp(
        home: AppConfigurationFailureScreen(
          message: '앱 설정을 확인할 수 없습니다. 관리자에게 문의해 주세요.',
        ),
      ),
    );
  }
}
