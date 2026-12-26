import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../l10n/l10n.dart';
import '../services/app_language_controller.dart';

/// 시작·복구·일반 앱 화면에 동일한 언어와 표준 위젯 번역을 적용하는 호스트
class LocalizedMaterialApp extends StatelessWidget {
  /// 인증 상태나 Navigator를 재생성하지 않고 언어를 변경할 앱 호스트 생성
  const LocalizedMaterialApp({
    required this.home,
    this.theme,
    this.title,
    this.debugShowCheckedModeBanner = false,
    super.key,
  });

  /// Navigator가 유지할 첫 화면
  final Widget home;

  /// 별도로 지정하지 않으면 공통 시작 화면 테마
  final ThemeData? theme;

  /// 기존 앱 생성자와의 호환을 위한 기본 제목
  final String? title;

  /// 개발 모드 배너 표시 여부
  final bool debugShowCheckedModeBanner;

  ThemeData get _localizedTheme {
    final base =
        theme ??
        ThemeData(
          colorScheme: ColorScheme.fromSeed(seedColor: AppColors.accent),
          scaffoldBackgroundColor: AppColors.background,
          useMaterial3: true,
        );
    if (AppLanguageController.instance.languageCode != 'ja') return base;
    const fallbacks = ['Hiragino Sans', 'Noto Sans CJK JP', 'Roboto'];
    return base.copyWith(
      textTheme: base.textTheme.apply(fontFamilyFallback: fallbacks),
      primaryTextTheme: base.primaryTextTheme.apply(
        fontFamilyFallback: fallbacks,
      ),
    );
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: AppLanguageController.instance,
    builder: (context, _) => MaterialApp(
      locale: AppLanguageController.instance.locale,
      supportedLocales: AppLocalizations.supportedLocales,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      title: title ?? appL10n.appTitle,
      onGenerateTitle: (context) => context.l10n.appTitle,
      debugShowCheckedModeBanner: debugShowCheckedModeBanner,
      theme: _localizedTheme,
      home: home,
    ),
  );
}
