import '../l10n/l10n.dart';

import 'dart:async';
import 'dart:io';
import 'dart:developer' as developer;

import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';

import '../app/app_constants.dart';
import '../services/app_update_service.dart';
import '../services/app_version_signals.dart';
import 'app_update_prompt.dart';
import 'localized_material_app.dart';
import 'language_selector.dart';
import '../services/app_language_controller.dart';

/// 로그인 초기화 전 정책을 확인하고 앱 전체 경로에 업데이트 제한을 적용하는 호스트
class AppVersionGate extends StatefulWidget {
  /// 첫 정책 확인 성공 후에만 [builder]로 앱 생성
  ///
  /// [createService] 미지정 시 모바일에서 패키지 정보와 앱 환경으로 서비스 생성
  const AppVersionGate({required this.builder, this.createService, super.key});

  /// 버전 정책을 통과한 앱의 지연 생성 함수
  final WidgetBuilder builder;

  /// 테스트 등에서 플랫폼 초기화와 정책 조회를 대체할 서비스 생성 함수
  final Future<AppUpdateService> Function()? createService;

  @override
  State<AppVersionGate> createState() => _AppVersionGateState();
}

class _AppVersionGateState extends State<AppVersionGate>
    with WidgetsBindingObserver {
  AppUpdateService? _service;
  Widget? _application;
  AppUpdate? _update;
  String? _dismissedVersion;
  bool _checking = false;
  bool _failed = false;
  bool _canStart = false;
  bool _queued = false;
  bool _apiRejected = false;
  static String get _defaultFailureMessage => appL10n.versionCheckFailed;
  int _languageGeneration = AppLanguageController.instance.generation;
  String _failureMessage = _defaultFailureMessage;

  bool get _enabled =>
      widget.createService != null || Platform.isIOS || Platform.isAndroid;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    AppVersionSignals.rejectedRequests.addListener(_onApiRejected);
    AppLanguageController.instance.addListener(_onLanguageChanged);
    if (_enabled) {
      unawaited(_check());
    } else {
      _canStart = true;
    }
  }

  @override
  void dispose() {
    AppVersionSignals.rejectedRequests.removeListener(_onApiRejected);
    AppLanguageController.instance.removeListener(_onLanguageChanged);
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (_enabled && state == AppLifecycleState.resumed) unawaited(_check());
  }

  void _onApiRejected() {
    if (!_enabled) return;
    _apiRejected = true;
    if (_checking) {
      // 확인 중 발생한 API 거부보다 오래된 정책으로 제한을 해제하는 상황 방지
      _queued = true;
      return;
    }
    unawaited(_check());
  }

  void _onLanguageChanged() {
    final generation = AppLanguageController.instance.generation;
    if (generation == _languageGeneration) return;
    _languageGeneration = generation;
    if (!_enabled) return;
    if (_checking) {
      _queued = true;
    } else {
      unawaited(_check());
    }
  }

  Future<void> _check() async {
    if (_checking) return;
    setState(() {
      _checking = true;
      _failed = false;
      _failureMessage = _defaultFailureMessage;
    });
    try {
      _service ??=
          await (widget.createService?.call() ??
                  AppUpdateService.create(platform: Platform.operatingSystem))
              .timeout(const Duration(seconds: 5));
      final update = await _service!.checkForUpdate();
      if (!mounted) return;
      if (!_queued) {
        _update = update;
        _canStart = update?.isRequired != true;
        _apiRejected = false;
      }
    } catch (error) {
      final status = error is AppVersionPolicyException
          ? error.statusCode
          : null;
      developer.log(
        'App version check failed: ${error.runtimeType}'
        '${status == null ? '' : ', HTTP $status'}',
        name: 'AppVersionGate',
      );
      // 정책을 알 수 없으면 필수 업데이트를 우회하지 않도록 재시도 화면 유지
      if (mounted) {
        _failed = true;
        if (status == 404) {
          _failureMessage = kDebugMode
              ? appL10n.versionPolicyMissingDebug
              : appL10n.versionServiceUnavailable;
        } else if (status == 503 &&
            AppLanguageController.instance.languageCode == 'ja') {
          _failureMessage = appL10n.japaneseContentUnavailable;
        }
      }
    } finally {
      if (mounted) {
        setState(() {
          _checking = false;
        });
        if (_queued) {
          _queued = false;
          unawaited(_check());
        }
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_canStart && _application == null) {
      _application = widget.builder(context);
    }
    final update = _update;
    final showUpdate =
        update != null &&
        (update.isRequired || update.version != _dismissedVersion);
    final blocked = _checking || _failed || _apiRejected || showUpdate;
    return Directionality(
      textDirection: TextDirection.ltr,
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (_application != null)
            ExcludeSemantics(
              excluding: blocked,
              child: AbsorbPointer(
                absorbing: blocked,
                child: ExcludeFocus(excluding: blocked, child: _application!),
              ),
            ),
          if (blocked)
            LocalizedMaterialApp(
              debugShowCheckedModeBanner: false,
              theme: ThemeData(
                colorScheme: ColorScheme.fromSeed(seedColor: AppColors.accent),
                scaffoldBackgroundColor: AppColors.background,
                useMaterial3: true,
              ),
              home: _checking
                  ? const Scaffold(
                      body: Center(child: CircularProgressIndicator()),
                    )
                  : showUpdate && (!_failed || update.isRequired)
                  ? AppUpdatePrompt(
                      key: ValueKey('${update.version}-${update.isRequired}'),
                      update: update,
                      onRetry: _check,
                      onLater: () => setState(() {
                        _dismissedVersion = update.version;
                      }),
                    )
                  : PopScope(
                      canPop: false,
                      child: Scaffold(
                        body: SafeArea(
                          child: Center(
                            child: Padding(
                              padding: const EdgeInsets.all(24),
                              child: Column(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Text(_failureMessage),
                                  const LanguageSelector(),
                                  const SizedBox(height: 16),
                                  FilledButton(
                                    onPressed: _check,
                                    child: Text(context.l10n.retry),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
            ),
        ],
      ),
    );
  }
}
