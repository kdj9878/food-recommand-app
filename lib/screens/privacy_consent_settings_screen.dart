import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';
import '../services/app_language_controller.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../app/app_constants.dart';
import '../models/consent_type.dart';
import '../models/optional_consent.dart';
import '../repositories/auth_repository.dart';
import '../repositories/privacy_consent_repository.dart';

/// 로그인 회원의 현재 개인정보 선택 동의를 조회·변경하는 화면.
class PrivacyConsentSettingsScreen extends StatefulWidget {
  /// 개인정보 및 동의 관리 화면 생성.
  const PrivacyConsentSettingsScreen({
    required this.consentRepository,
    this.onConsentChanged,
    this.openDocument,
    super.key,
  });

  /// 현재 선택 동의를 조회하고 변경할 저장소.
  final PrivacyConsentRepository consentRepository;

  /// 서버 동의 저장 후 화면 종료 여부와 무관하게 로컬 처리 기준을 반영하는 콜백
  final Future<void> Function(ConsentType type, bool agreed)? onConsentChanged;

  /// 테스트 또는 플랫폼별 문서 전문 열기 동작.
  final Future<bool> Function(Uri uri)? openDocument;

  @override
  State<PrivacyConsentSettingsScreen> createState() =>
      _PrivacyConsentSettingsScreenState();
}

class _PrivacyConsentSettingsScreenState
    extends State<PrivacyConsentSettingsScreen>
    with LanguageAwareState<PrivacyConsentSettingsScreen> {
  List<OptionalConsent>? _consents;
  final Set<String> _updatingDocumentIds = {};
  String? _errorMessage;

  @override
  void onLanguageChanged() {
    setState(() {
      _consents = null;
      _errorMessage = null;
    });
    _loadConsents();
  }

  @override
  void initState() {
    super.initState();
    _loadConsents();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: Text(
          context.l10n.privacySettings,
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: _buildBody(),
    );
  }

  Widget _buildBody() {
    if (_consents == null && _errorMessage == null) {
      return const Center(child: CircularProgressIndicator.adaptive());
    }
    if (_consents == null) {
      return _ConsentLoadFailure(
        message: _errorMessage!,
        onRetry: _loadConsents,
      );
    }

    final consents = _consents!;
    return RefreshIndicator(
      onRefresh: _loadConsents,
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.fromLTRB(18, 18, 18, 28),
        children: [
          Text(
            appL10n.optionalConsent,
            style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900),
          ),
          const SizedBox(height: 8),
          Text(
            appL10n.optionalConsentNotice,
            style: TextStyle(color: AppColors.muted, height: 1.45),
          ),
          if (_errorMessage != null) ...[
            const SizedBox(height: 12),
            Text(
              _errorMessage!,
              style: const TextStyle(color: AppColors.accentDark),
            ),
          ],
          const SizedBox(height: 18),
          if (consents.isEmpty)
            const _EmptyConsentCard()
          else
            Card(
              margin: EdgeInsets.zero,
              color: Colors.white,
              child: Column(
                children: [
                  for (var index = 0; index < consents.length; index++) ...[
                    _OptionalConsentTile(
                      consent: consents[index],
                      updating: _updatingDocumentIds.contains(
                        consents[index].documentId,
                      ),
                      onChanged: (agreed) =>
                          _requestUpdate(consents[index], agreed),
                      onOpenDocument: () => _openDocument(consents[index]),
                    ),
                    if (index != consents.length - 1)
                      const Divider(height: 1, color: AppColors.divider),
                  ],
                ],
              ),
            ),
        ],
      ),
    );
  }

  Future<void> _loadConsents() async {
    final generation = contentGeneration;
    try {
      final consents = await widget.consentRepository.getOptionalConsents();
      if (!isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _consents = consents;
        _errorMessage = null;
      });
    } catch (_) {
      if (!isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _errorMessage = appL10n.privacySettingsFailed;
      });
    }
  }

  Future<void> _requestUpdate(OptionalConsent consent, bool agreed) async {
    if (!agreed) {
      final confirmed = await _confirmWithdrawal(consent);
      if (confirmed != true || !mounted) {
        return;
      }
    }
    await _updateConsent(consent, agreed);
  }

  Future<bool?> _confirmWithdrawal(OptionalConsent consent) {
    final isHistoryUsage = consent.type == ConsentType.historyUsage;
    final dialogTitle = consent.title.endsWith(appL10n.agree)
        ? appL10n.withdrawItemConfirmation((consent.title).toString())
        : appL10n.withdrawConsentConfirmation((consent.title).toString());
    return showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(dialogTitle),
        content: Text(
          isHistoryUsage
              ? appL10n.withdrawHistoryExplanation
              : appL10n.withdrawOptionalExplanation,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(appL10n.cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(appL10n.withdrawConsent),
          ),
        ],
      ),
    );
  }

  Future<void> _updateConsent(OptionalConsent consent, bool agreed) async {
    final generation = contentGeneration;
    final presentationLanguage = AppLanguageController.instance.languageCode;
    setState(() {
      _updatingDocumentIds.add(consent.documentId);
      _errorMessage = null;
    });
    var serverUpdated = false;
    try {
      final updated = await widget.consentRepository.updateOptionalConsent(
        documentId: consent.documentId,
        agreed: agreed,
        presentationLanguage: presentationLanguage,
      );
      serverUpdated = true;
      // 서버에 저장된 결정은 화면을 닫은 뒤에도 로컬 처리 기준에 반영
      await widget.onConsentChanged?.call(updated.type, updated.agreed);
      if (!isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _consents = _consents!
            .map(
              (candidate) => candidate.documentId == updated.documentId
                  ? updated
                  : candidate,
            )
            .toList(growable: false);
      });
    } on AuthException {
      if (serverUpdated) {
        try {
          await widget.consentRepository.updateOptionalConsent(
            documentId: consent.documentId,
            agreed: consent.agreed,
            presentationLanguage: presentationLanguage,
          );
        } on AuthException {
          // 서버 상태는 다음 화면 조회에서 다시 동기화
        }
      }
      if (isCurrentContent(generation)) {
        setState(() {
          _errorMessage = appL10n.privacySettingsUpdateFailed;
        });
      }
    } finally {
      if (mounted) {
        setState(() {
          _updatingDocumentIds.remove(consent.documentId);
        });
      }
    }
  }

  Future<void> _openDocument(OptionalConsent consent) async {
    final bool opened;
    try {
      final openDocument = widget.openDocument;
      opened = openDocument == null
          ? await launchUrl(consent.contentUrl)
          : await openDocument(consent.contentUrl);
    } on PlatformException {
      // URL 실행 채널 실패를 사용자 안내 가능한 열기 실패로 변환
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(appL10n.documentOpenFailed)));
      }
      return;
    }
    if (!opened && mounted) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(appL10n.documentOpenFailed)));
    }
  }
}

class _OptionalConsentTile extends StatelessWidget {
  const _OptionalConsentTile({
    required this.consent,
    required this.updating,
    required this.onChanged,
    required this.onOpenDocument,
  });

  final OptionalConsent consent;
  final bool updating;
  final ValueChanged<bool> onChanged;
  final VoidCallback onOpenDocument;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 10, 4, 10),
      child: Row(
        children: [
          Expanded(
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 8),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    consent.title,
                    style: const TextStyle(fontWeight: FontWeight.w900),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    context.l10n.lastUpdated(
                      (_formatRevisionDate(consent.effectiveAt)).toString(),
                    ),
                    style: const TextStyle(
                      color: AppColors.muted,
                      fontSize: 13,
                    ),
                  ),
                ],
              ),
            ),
          ),
          IconButton(
            tooltip: context.l10n.documentAccessibilityLabel(
              (consent.title).toString(),
            ),
            onPressed: onOpenDocument,
            icon: const Icon(Icons.description_outlined),
          ),
          Switch(
            key: ValueKey('optionalConsentSwitch-${consent.documentId}'),
            value: consent.agreed,
            onChanged: updating ? null : onChanged,
          ),
        ],
      ),
    );
  }

  String _formatRevisionDate(DateTime effectiveAt) {
    final localDate = effectiveAt.toLocal();
    return '${localDate.year}. ${localDate.month}. ${localDate.day}.';
  }
}

class _ConsentLoadFailure extends StatelessWidget {
  const _ConsentLoadFailure({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(message, textAlign: TextAlign.center),
            const SizedBox(height: 16),
            OutlinedButton(onPressed: onRetry, child: Text(context.l10n.retry)),
          ],
        ),
      ),
    );
  }
}

class _EmptyConsentCard extends StatelessWidget {
  const _EmptyConsentCard();

  @override
  Widget build(BuildContext context) {
    return Card(
      margin: EdgeInsets.zero,
      color: Colors.white,
      child: Padding(
        padding: EdgeInsets.all(20),
        child: Text(context.l10n.noOptionalConsent),
      ),
    );
  }
}
