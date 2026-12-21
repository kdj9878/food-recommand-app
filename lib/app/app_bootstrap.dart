import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';

import '../config/api_config.dart';
import '../config/ad_unit_ids.dart';
import '../config/app_env.dart';
import '../config/build_features.dart';
import '../models/user_profile.dart';
import '../repositories/api_auth_repository.dart';
import '../repositories/apple_sign_in_authenticator.dart';
import '../repositories/api_food_repository.dart';
import '../repositories/auth_repository.dart';
import '../repositories/auth_session_store.dart';
import '../repositories/auth_token_refresh_service.dart';
import '../repositories/authenticated_request_executor.dart';
import '../repositories/google_sign_in_authenticator.dart';
import '../repositories/history_usage_consent_repository.dart';
import '../repositories/provider_sso_authenticator.dart';
import '../screens/app_configuration_failure_screen.dart';
import '../screens/session_restore_failure_screen.dart';
import '../screens/required_reconsent_screen.dart';
import '../services/installation_session_reset_service.dart';
import '../services/onboarding_progress_store.dart';
import '../services/pending_behavior_event_queue.dart';
import '../services/personal_data_processing_consent_service.dart';
import 'app_constants.dart';
import 'global_error_handler.dart';
import 'recommend_food_app.dart';

/// 앱 초기화 상태를 보여주고 준비가 끝나면 실제 앱으로 전환.
class AppBootstrap extends StatefulWidget {
  /// 앱 초기화 흐름을 호스팅하는 루트 위젯 생성
  const AppBootstrap({super.key});

  @override
  State<AppBootstrap> createState() => _AppBootstrapState();
}

class _AppBootstrapState extends State<AppBootstrap> {
  static const _minimumLaunchDuration = Duration(milliseconds: 300);

  Widget _root = const _LaunchMaterialApp();
  bool _isStarting = false;
  bool _errorHandlingConfigured = false;
  bool _adsInitializationStarted = false;
  final Completer<void> _launchScreenRendered = Completer<void>();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_launchScreenRendered.isCompleted) {
        _launchScreenRendered.complete();
      }
    });
    unawaited(_start());
  }

  /// 플랫폼 서비스와 저장소를 초기화하고 준비된 앱 또는 복구 화면을 표시
  ///
  /// 중복 실행은 무시함 시작 화면이 최소 시간 동안 보이도록 앱 생성과
  /// 대기 시간을 병렬로 진행하며, 오류 종류에 따라 재시도 가능 여부를 구분함
  Future<void> _start() async {
    if (_isStarting) {
      // 재시도 버튼 연타로 저장소 복원과 토큰 갱신이 중복 실행되는 상황 방지
      return;
    }
    _isStarting = true;
    if (mounted) {
      setState(() {
        _root = const _LaunchMaterialApp();
      });
    }

    final minimumLaunchTime = _waitForMinimumLaunchTime();
    try {
      await _preparePlatformServices();
      final app = await _createApp();
      await minimumLaunchTime;
      _show(app);
    } on SessionRestoreException catch (error) {
      // 네트워크 등 일시 실패는 사용자가 같은 초기화 흐름을 재시도할 수 있게 표시
      await minimumLaunchTime;
      _showFailure(error.message);
    } on DeviceIdStorageException catch (error) {
      await recordNonFatalError(
        error.cause,
        error.stackTrace,
        reason: 'Failed to persist the authentication device ID.',
      );
      await minimumLaunchTime;
      _showFailure('기기 인증 정보를 안전하게 저장할 수 없습니다. 다시 시도해 주세요.');
    } on AppConfigurationException {
      // 잘못된 배포 설정은 재시도로 바뀌지 않으므로 별도 실패 화면 사용
      await minimumLaunchTime;
      _showConfigurationFailure();
    } catch (error, stackTrace) {
      await recordNonFatalError(
        error,
        stackTrace,
        reason: 'Failed to initialize the application.',
      );
      await minimumLaunchTime;
      _showFailure('앱을 시작할 수 없습니다. 잠시 후 다시 시도해 주세요.');
    } finally {
      _isStarting = false;
    }
  }

  Future<void> _waitForMinimumLaunchTime() async {
    await _launchScreenRendered.future;
    await Future<void>.delayed(_minimumLaunchDuration);
  }

  Future<void> _preparePlatformServices() async {
    BuildFeatures.validate();
    if (!_errorHandlingConfigured) {
      await configureGlobalErrorHandling();
      _errorHandlingConfigured = true;
    }
    if (!_adsInitializationStarted) {
      _adsInitializationStarted = true;
      unawaited(_initializeAds());
    }
  }

  /// 환경 설정, 인증 저장소, Repository를 연결하고 기존 로그인 상태를 복원
  ///
  /// 로그인 복원에 성공하면 이력 활용 동의를 확인해 미전송 이벤트를 처리함
  /// 튜토리얼 플래그는 서로 독립적이므로 병렬 조회해 시작 시간을 줄임
  Future<Widget> _createApp() async {
    final processing = PersonalDataProcessingConsentService.instance;
    final sessionRevision = processing.sessionRevision;
    final env = await AppEnv.load();
    AdUnitIds.configure(env);
    final apiConfig = ApiConfig(baseUrl: env.apiBaseUrl);
    apiConfig.validate();
    final sessionStore = SecureAuthSessionStore();
    await InstallationSessionResetService(
      installationStateStore: SharedPreferencesInstallationStateStore(),
      sessionStore: sessionStore,
    ).resetSessionIfFirstLaunch();
    final tokenRefresher = AuthTokenRefreshService(
      apiConfig: apiConfig,
      sessionStore: sessionStore,
    );
    final requestExecutor = AuthenticatedRequestExecutor(
      sessionStore: sessionStore,
      tokenRefresher: tokenRefresher,
    );
    final pendingBehaviorEventQueue = PendingBehaviorEventQueue(
      store: SharedPreferencesPendingBehaviorEventStore(),
    );
    final foodRepository = ApiFoodRepository(
      apiConfig: apiConfig,
      sessionStore: sessionStore,
      authenticatedRequestExecutor: requestExecutor,
      pendingBehaviorEventQueue: pendingBehaviorEventQueue,
    );
    final authRepository = ApiAuthRepository(
      apiConfig: apiConfig,
      sessionStore: sessionStore,
      tokenRefresher: tokenRefresher,
      deviceId: await sessionStore.getOrCreateDeviceId(),
      platform: Platform.operatingSystem,
      authenticator: ProviderSsoAuthenticator(
        googleAuthenticator: GoogleSignInAuthenticator(
          clientId: env.googleClientId,
          serverClientId: env.googleServerClientId,
        ),
        appleAuthenticator: AppleSignInAuthenticator(),
      ),
      clearPendingBehaviorEvents: foodRepository.clearPendingBehaviorEvents,
    );

    final restoredProfile = await authRepository.restoreSession();
    if (!processing.isCurrentSession(sessionRevision)) {
      throw const SessionRestoreException('로그인 상태가 변경되었습니다. 다시 시도해 주세요.');
    }
    if (restoredProfile != null) {
      final pendingRequiredConsents = await authRepository
          .getPendingRequiredConsents();
      if (pendingRequiredConsents.isNotEmpty) {
        await SystemChrome.setPreferredOrientations([
          DeviceOrientation.portraitUp,
        ]);
        return _BootstrapMaterialApp(
          key: const ValueKey('requiredReconsentApp'),
          home: RequiredReconsentScreen(
            authRepository: authRepository,
            initialDocuments: pendingRequiredConsents,
            onCompleted: _start,
            onLogout: () async {
              await Future.wait([
                PersonalDataProcessingConsentService.instance.reset(),
                authRepository.signOut(),
              ]);
              await _start();
            },
          ),
        );
      }
      final request = processing.beginRequest();
      final optionalConsents = await authRepository.getOptionalConsents();
      if (!processing.isCurrentRequest(request)) {
        throw const SessionRestoreException('로그인 상태가 변경되었습니다. 다시 시도해 주세요.');
      }
      await processing.applyConsents(optionalConsents, request: request);
      if (!processing.isCurrentRequest(request)) {
        throw const SessionRestoreException('로그인 상태가 변경되었습니다. 다시 시도해 주세요.');
      }
      final consent = await (authRepository as HistoryUsageConsentRepository)
          .getHistoryUsageConsent();
      if (consent.consented) {
        // 동의가 유지된 회원의 이벤트만 원래 멱등 ID로 재전송
        await foodRepository.flushPendingBehaviorEvents();
      } else {
        // 이전 실행에서 남은 이벤트도 철회된 동의 범위로 전송하지 않도록 제거
        await foodRepository.clearPendingBehaviorEvents();
      }
    } else {
      await PersonalDataProcessingConsentService.instance.reset();
    }
    final onboardingProgressStore = SharedPreferencesOnboardingProgressStore();
    // 독립적인 로컬 조회를 병렬 실행하며 배열 순서는 앱 생성자의 플래그와 일치
    final onboardingResults = await Future.wait<bool>([
      onboardingProgressStore.shouldShowOnboarding(),
      onboardingProgressStore.shouldShowGestureHint(),
      onboardingProgressStore.shouldShowLikeTutorial(),
      onboardingProgressStore.shouldShowRouletteTutorial(),
      onboardingProgressStore.shouldShowLikedFoodsButtonTutorial(),
    ]);

    await SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
    return RecommendFoodApp(
      key: const ValueKey('recommendFoodApp'),
      foodRepository: foodRepository,
      authRepository: authRepository,
      userProfile: restoredProfile ?? const UserProfile.guest(),
      onboardingProgressStore: onboardingProgressStore,
      showOnboarding: onboardingResults[0],
      showGestureHint: onboardingResults[1],
      showLikeTutorial: onboardingResults[2],
      showRouletteTutorial: onboardingResults[3],
      showLikedFoodsButtonTutorial: onboardingResults[4],
    );
  }

  Future<void> _initializeAds() async {
    try {
      await MobileAds.instance.initialize();
    } catch (error, stackTrace) {
      await recordNonFatalError(
        error,
        stackTrace,
        reason: 'Failed to initialize mobile ads.',
      );
    }
  }

  void _show(Widget root) {
    if (!mounted) {
      return;
    }
    setState(() {
      _root = root;
    });
  }

  void _showFailure(String message) {
    _show(
      _BootstrapMaterialApp(
        key: const ValueKey('sessionRestoreFailure'),
        home: SessionRestoreFailureScreen(message: message, onRetry: start),
      ),
    );
  }

  void _showConfigurationFailure() {
    _show(
      const _BootstrapMaterialApp(
        key: ValueKey('configurationFailure'),
        home: AppConfigurationFailureScreen(
          message: '앱 설정을 확인할 수 없습니다. 관리자에게 문의해 주세요.',
        ),
      ),
    );
  }

  Future<void> start() => _start();

  @override
  Widget build(BuildContext context) {
    return AnimatedSwitcher(
      duration: const Duration(milliseconds: 250),
      child: _root,
    );
  }
}

class _LaunchMaterialApp extends StatelessWidget {
  const _LaunchMaterialApp();

  @override
  Widget build(BuildContext context) {
    return const _BootstrapMaterialApp(
      key: ValueKey('launchScreen'),
      home: AppLaunchScreen(),
    );
  }
}

class _BootstrapMaterialApp extends StatelessWidget {
  const _BootstrapMaterialApp({required this.home, super.key});

  final Widget home;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: AppColors.accent),
        scaffoldBackgroundColor: AppColors.background,
        useMaterial3: true,
      ),
      home: home,
    );
  }
}

/// 네이티브 시작 화면과 동일한 배경 위에 초기화 진행 상태를 표시.
class AppLaunchScreen extends StatelessWidget {
  /// 네이티브 시작 화면과 동일한 Flutter 시작 화면 생성
  const AppLaunchScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      body: Center(
        child: Image(
          image: AssetImage(AppAssets.launchLogo),
          width: 300,
          fit: BoxFit.contain,
          semanticLabel: '메추리, Menu Recommendation List',
        ),
      ),
    );
  }
}
