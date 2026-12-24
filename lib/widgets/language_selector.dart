import 'package:flutter/material.dart';

import '../l10n/l10n.dart';
import '../services/app_language_controller.dart';

/// 로그인 전·동의·설정 화면에서 공유하는 기기 언어 선택 진입점
class LanguageSelector extends StatelessWidget {
  /// [compact]이면 아이콘 버튼, 아니면 현재 선택이 있는 설정 행 생성
  const LanguageSelector({this.compact = false, super.key});

  /// 좁은 상단 영역에 사용할 아이콘 표시 여부
  final bool compact;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: AppLanguageController.instance,
    builder: (context, _) {
      final language = AppLanguageController.instance;
      final label = switch (language.selectedLanguage) {
        'ko' => '한국어',
        'ja' => '日本語',
        _ => context.l10n.systemLanguage,
      };
      if (compact) {
        return IconButton(
          key: const ValueKey('languageSelector'),
          tooltip: context.l10n.languageLabel,
          onPressed: language.isSaving ? null : () => _show(context),
          icon: const Icon(Icons.language),
        );
      }
      return ListTile(
        key: const ValueKey('languageSelector'),
        leading: const Icon(Icons.language),
        title: Text(context.l10n.languageLabel),
        subtitle: Text(label),
        trailing: const Icon(Icons.chevron_right),
        onTap: language.isSaving ? null : () => _show(context),
      );
    },
  );

  Future<void> _show(BuildContext context) => showDialog<void>(
    context: context,
    builder: (dialogContext) => ListenableBuilder(
      listenable: AppLanguageController.instance,
      builder: (context, _) => SimpleDialog(
        title: Text(context.l10n.languageLabel),
        children: [
          for (final code in <String?>[null, 'ko', 'ja'])
            ListTile(
              key: ValueKey('language-${code ?? 'system'}'),
              title: Text(switch (code) {
                'ko' => '한국어',
                'ja' => '日本語',
                _ => context.l10n.systemLanguage,
              }),
              trailing: AppLanguageController.instance.selectedLanguage == code
                  ? const Icon(Icons.check)
                  : null,
              enabled: !AppLanguageController.instance.isSaving,
              onTap: () async {
                try {
                  await AppLanguageController.instance.select(code);
                  if (dialogContext.mounted) Navigator.of(dialogContext).pop();
                } catch (_) {
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(content: Text(context.l10n.languageSaveFailed)),
                    );
                  }
                }
              },
            ),
        ],
      ),
    ),
  );
}
