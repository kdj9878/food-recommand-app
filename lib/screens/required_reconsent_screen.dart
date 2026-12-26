import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';
import '../widgets/language_selector.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../app/app_constants.dart';
import '../models/consent_document.dart';
import '../repositories/auth_repository.dart';

/// 중요 필수 문서에 다시 동의하기 전 서비스 진입을 막는 화면.
class RequiredReconsentScreen extends StatefulWidget {
  /// 현재 재동의 문서와 완료·로그아웃 후속 동작으로 화면 생성.
  const RequiredReconsentScreen({
    required this.authRepository,
    required this.initialDocuments,
    required this.onCompleted,
    required this.onLogout,
    this.openDocument,
    super.key,
  });

  /// 재동의 조회와 저장을 수행할 인증 저장소.
  final AuthRepository authRepository;

  /// 서버에서 확인한 현재 중요 필수 문서.
  final List<ConsentDocument> initialDocuments;

  /// 재동의 저장 완료 후 서비스 진입 동작.
  final Future<void> Function() onCompleted;

  /// 재동의를 거부하고 인증 세션을 종료하는 동작.
  final Future<void> Function() onLogout;

  /// 테스트 또는 플랫폼별 전문 열기 동작.
  final Future<bool> Function(Uri uri)? openDocument;

  @override
  State<RequiredReconsentScreen> createState() =>
      _RequiredReconsentScreenState();
}

class _RequiredReconsentScreenState extends State<RequiredReconsentScreen>
    with LanguageAwareState<RequiredReconsentScreen> {
  late List<ConsentDocument> _documents;
  final Set<String> _selectedDocumentIds = {};
  bool _isBusy = false;
  String? _errorMessage;

  @override
  void onLanguageChanged() {
    setState(() {
      _documents = const [];
      _selectedDocumentIds.clear();
      _errorMessage = null;
    });
    _reloadDocuments();
  }

  Future<void> _reloadDocuments() async {
    final generation = contentGeneration;
    setState(() => _isBusy = true);
    try {
      final documents = await widget.authRepository
          .getPendingRequiredConsents();
      if (!isCurrentContent(generation)) return;
      if (documents.isEmpty) {
        // 다른 기기에서 완료한 동의를 다시 요구하지 않도록 서비스 진입 재개
        await widget.onCompleted();
        return;
      }
      setState(() => _documents = List.unmodifiable(documents));
    } catch (_) {
      if (isCurrentContent(generation)) {
        setState(() => _errorMessage = appL10n.requiredDocumentsRetry);
      }
    } finally {
      if (isCurrentContent(generation)) setState(() => _isBusy = false);
    }
  }

  @override
  void initState() {
    super.initState();
    _documents = List.unmodifiable(widget.initialDocuments);
  }

  bool get _allSelected =>
      _documents.isNotEmpty &&
      _documents.every(
        (document) => _selectedDocumentIds.contains(document.id),
      );

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          actions: const [LanguageSelector(compact: true)],
          automaticallyImplyLeading: false,
          backgroundColor: AppColors.background,
          title: Text(
            context.l10n.requiredReconsentTitle,
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: SafeArea(
          child: Column(
            children: [
              if (_documents.isEmpty && !_isBusy)
                TextButton(
                  onPressed: _reloadDocuments,
                  child: Text(context.l10n.retry),
                ),
              Expanded(
                child: ListView(
                  padding: const EdgeInsets.fromLTRB(18, 20, 18, 12),
                  children: [
                    Text(
                      context.l10n.requiredReconsentInstruction,
                      style: TextStyle(
                        fontSize: 22,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      context.l10n.requiredReconsentExplanation,
                      style: TextStyle(color: AppColors.muted, height: 1.45),
                    ),
                    if (_errorMessage != null) ...[
                      const SizedBox(height: 16),
                      Text(
                        _errorMessage!,
                        key: const Key('required-reconsent-error'),
                        style: const TextStyle(color: Colors.red),
                      ),
                    ],
                    const SizedBox(height: 22),
                    CheckboxListTile(
                      key: const Key('required-reconsent-all'),
                      contentPadding: EdgeInsets.zero,
                      value: _allSelected,
                      title: Text(
                        context.l10n.agreeAll,
                        style: TextStyle(fontWeight: FontWeight.w800),
                      ),
                      onChanged: _isBusy ? null : (_) => _toggleAll(),
                    ),
                    const Divider(color: AppColors.divider),
                    for (final document in _documents)
                      ListTile(
                        key: Key('required-reconsent-${document.id}'),
                        contentPadding: EdgeInsets.zero,
                        leading: Checkbox(
                          value: _selectedDocumentIds.contains(document.id),
                          onChanged: _isBusy
                              ? null
                              : (_) => _toggleDocument(document.id),
                        ),
                        title: Text(
                          context.l10n.requiredConsentLabel(
                            (document.title).toString(),
                          ),
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                        trailing: IconButton(
                          tooltip: context.l10n.readFullDocument,
                          onPressed: _isBusy
                              ? null
                              : () => _openDocument(document),
                          icon: const Icon(Icons.chevron_right_rounded),
                        ),
                        onTap: _isBusy
                            ? null
                            : () => _toggleDocument(document.id),
                      ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(18, 8, 18, 18),
                child: Column(
                  children: [
                    FilledButton(
                      key: const Key('agree-required-consents'),
                      onPressed: _allSelected && !_isBusy ? _agree : null,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(52),
                        backgroundColor: AppColors.ink,
                        foregroundColor: Colors.white,
                      ),
                      child: _isBusy
                          ? const SizedBox.square(
                              dimension: 22,
                              child: CircularProgressIndicator(
                                strokeWidth: 2,
                                color: Colors.white,
                              ),
                            )
                          : Text(context.l10n.agreeAndContinue),
                    ),
                    TextButton(
                      key: const Key('logout-without-reconsent'),
                      onPressed: _isBusy ? null : _logout,
                      child: Text(context.l10n.logout),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  void _toggleAll() {
    setState(() {
      if (_allSelected) {
        _selectedDocumentIds.clear();
      } else {
        _selectedDocumentIds
          ..clear()
          ..addAll(_documents.map((document) => document.id));
      }
    });
  }

  void _toggleDocument(String documentId) {
    setState(() {
      if (!_selectedDocumentIds.add(documentId)) {
        _selectedDocumentIds.remove(documentId);
      }
    });
  }

  Future<void> _agree() async {
    setState(() {
      _isBusy = true;
      _errorMessage = null;
    });
    try {
      await widget.authRepository.agreeToRequiredConsents(
        Set.unmodifiable(_selectedDocumentIds),
      );
      await widget.onCompleted();
    } on AuthException catch (error) {
      await _recoverAfterSaveFailure(error.message);
    } finally {
      if (mounted) {
        setState(() => _isBusy = false);
      }
    }
  }

  Future<void> _recoverAfterSaveFailure(String message) async {
    try {
      final pending = await widget.authRepository.getPendingRequiredConsents();
      if (pending.isEmpty) {
        // 저장 성공 응답만 유실된 경우 중복 동의 없이 서비스 진입
        await widget.onCompleted();
        return;
      }
      if (mounted) {
        setState(() {
          _documents = List.unmodifiable(pending);
          _selectedDocumentIds.clear();
          _errorMessage = appL10n.reviewLatestDocument((message).toString());
        });
      }
    } on AuthException {
      if (mounted) {
        setState(() => _errorMessage = message);
      }
    }
  }

  Future<void> _logout() async {
    setState(() => _isBusy = true);
    try {
      await widget.onLogout();
    } on AuthException catch (error) {
      if (mounted) {
        setState(() => _errorMessage = error.message);
      }
    } finally {
      if (mounted) {
        setState(() => _isBusy = false);
      }
    }
  }

  Future<void> _openDocument(ConsentDocument document) async {
    try {
      final opened = widget.openDocument == null
          ? await launchUrl(document.contentUrl)
          : await widget.openDocument!(document.contentUrl);
      if (!opened && mounted) {
        _showOpenFailure();
      }
    } on PlatformException {
      if (mounted) {
        _showOpenFailure();
      }
    }
  }

  void _showOpenFailure() {
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(SnackBar(content: Text(appL10n.documentOpenFailed)));
  }
}
