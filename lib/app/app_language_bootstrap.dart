import 'dart:async';

import 'package:flutter/material.dart';

import '../l10n/l10n.dart';
import '../services/app_language_controller.dart';
import '../widgets/localized_material_app.dart';
import 'app_constants.dart';

/// 정책 요청·인증 복원보다 먼저 기기 언어를 복원하는 시작 경계
class AppLanguageBootstrap extends StatefulWidget {
  /// 언어 로드 성공 후에만 [child]를 마운트하는 시작 위젯 생성
  const AppLanguageBootstrap({required this.child, super.key});

  /// 언어 복원 뒤 시작할 정책 확인·앱 초기화 화면
  final Widget child;

  @override
  State<AppLanguageBootstrap> createState() => _AppLanguageBootstrapState();
}

class _AppLanguageBootstrapState extends State<AppLanguageBootstrap> {
  bool _ready = false;
  bool _failed = false;

  @override
  void initState() {
    super.initState();
    unawaited(_load());
  }

  Future<void> _load() async {
    setState(() => _failed = false);
    try {
      await AppLanguageController.instance.initialize();
      if (mounted) setState(() => _ready = true);
    } catch (_) {
      if (mounted) setState(() => _failed = true);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_ready) return widget.child;
    if (_failed) {
      return LocalizedMaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(context.l10n.languageLoadFailed),
                    const SizedBox(height: 16),
                    FilledButton(
                      onPressed: _load,
                      child: Text(context.l10n.retry),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      );
    }
    return const Directionality(
      textDirection: TextDirection.ltr,
      child: ColoredBox(
        color: AppColors.background,
        child: Center(
          child: Image(image: AssetImage(AppAssets.launchLogo), width: 300),
        ),
      ),
    );
  }
}
