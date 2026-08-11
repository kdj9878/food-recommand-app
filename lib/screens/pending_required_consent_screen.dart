import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../app/app_constants.dart';
import '../models/consent_document.dart';
import '../repositories/auth_repository.dart';

/// 로그인 회원의 현재 필수 문서 동의를 받는 제한 화면.
class PendingRequiredConsentScreen extends StatefulWidget {
  /// 동의가 필요한 현재 문서와 완료 후 앱 재개 동작을 포함한 화면 생성.
  const PendingRequiredConsentScreen({
    required this.authRepository,
    required this.initialDocuments,
    required this.onCompleted,
    required this.onLogout,
    this.openDocument,
    super.key,
  });

  /// 현재 필수 동의 조회와 저장을 제공하는 인증 저장소.
  final AuthRepository authRepository;

  /// 로그인 복원 직후 조회한 동의 대상 문서.
  final List<ConsentDocument> initialDocuments;

  /// 필수 동의 저장 완료 후 앱 초기화를 재개할 콜백.
  final Future<void> Function() onCompleted;

  /// 필수 동의를 진행하지 않는 회원의 로그아웃 콜백.
  final Future<void> Function() onLogout;

  /// 테스트 또는 플랫폼별 문서 전문 열기 동작.
  final Future<bool> Function(Uri uri)? openDocument;

  @override
  State<PendingRequiredConsentScreen> createState() =>
      _PendingRequiredConsentScreenState();
}

class _PendingRequiredConsentScreenState
    extends State<PendingRequiredConsentScreen> {
  late List<ConsentDocument> _documents;
  final Set<String> _selectedDocumentIds = {};
  bool _isSubmitting = false;
  String? _errorMessage;

  bool get _allSelected =>
      _documents.isNotEmpty &&
      _documents.every(
        (document) => _selectedDocumentIds.contains(document.id),
      );

  @override
  void initState() {
    super.initState();
    _documents = widget.initialDocuments;
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          automaticallyImplyLeading: false,
          backgroundColor: AppColors.background,
          title: const Text(
            '필수 개인정보 문서 동의',
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: SafeArea(
          child: Column(
            children: [
              Expanded(
                child: ListView(
                  padding: const EdgeInsets.fromLTRB(18, 20, 18, 12),
                  children: [
                    const Text(
                      '개정된 필수 문서를 확인해 주세요',
                      style: TextStyle(
                        fontSize: 22,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 8),
                    const Text(
                      '서비스를 계속 이용하려면 개정된 필수 문서에 동의해야 합니다.',
                      style: TextStyle(color: AppColors.muted, height: 1.45),
                    ),
                    if (_errorMessage case final message?) ...[
                      const SizedBox(height: 14),
                      Text(message, style: const TextStyle(color: Colors.red)),
                    ],
                    const SizedBox(height: 22),
                    for (final document in _documents)
                      _RequiredConsentRow(
                        key: Key('required-consent-${document.id}'),
                        document: document,
                        selected: _selectedDocumentIds.contains(document.id),
                        enabled: !_isSubmitting,
                        onChanged: () => _toggle(document.id),
                        onOpen: () => _openDocument(document),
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
                      onPressed: _allSelected && !_isSubmitting
                          ? _submit
                          : null,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(52),
                        backgroundColor: AppColors.ink,
                        foregroundColor: Colors.white,
                        disabledBackgroundColor: AppColors.border,
                      ),
                      child: Text(
                        _isSubmitting ? '처리 중...' : '동의하고 계속하기',
                        style: const TextStyle(fontWeight: FontWeight.w900),
                      ),
                    ),
                    TextButton(
                      onPressed: _isSubmitting ? null : widget.onLogout,
                      child: const Text('로그아웃'),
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

  void _toggle(String documentId) {
    setState(() {
      _errorMessage = null;
      if (!_selectedDocumentIds.add(documentId)) {
        _selectedDocumentIds.remove(documentId);
      }
    });
  }

  Future<void> _submit() async {
    setState(() {
      _isSubmitting = true;
      _errorMessage = null;
    });
    try {
      await widget.authRepository.agreeToRequiredConsents(
        _documents.map((document) => document.id),
      );
      await widget.onCompleted();
    } on AuthException catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _errorMessage = error.message;
      });
      await _reloadDocuments();
    } finally {
      if (mounted) {
        setState(() {
          _isSubmitting = false;
        });
      }
    }
  }

  Future<void> _reloadDocuments() async {
    try {
      final documents = await widget.authRepository
          .getPendingRequiredConsents();
      if (!mounted) {
        return;
      }
      if (documents.isEmpty) {
        await widget.onCompleted();
        return;
      }
      setState(() {
        _documents = documents;
        _selectedDocumentIds.clear();
      });
    } on AuthException {
      // 직전 저장 오류를 유지한 채 사용자의 재시도 대기
    }
  }

  Future<void> _openDocument(ConsentDocument document) async {
    final openDocument = widget.openDocument;
    final opened = openDocument == null
        ? await launchUrl(document.contentUrl)
        : await openDocument(document.contentUrl);
    if (!opened && mounted) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('문서 전문을 열 수 없습니다.')));
    }
  }
}

class _RequiredConsentRow extends StatelessWidget {
  const _RequiredConsentRow({
    required this.document,
    required this.selected,
    required this.enabled,
    required this.onChanged,
    required this.onOpen,
    super.key,
  });

  final ConsentDocument document;
  final bool selected;
  final bool enabled;
  final VoidCallback onChanged;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Checkbox(
          value: selected,
          onChanged: enabled ? (_) => onChanged() : null,
        ),
        Expanded(
          child: InkWell(
            onTap: enabled ? onChanged : null,
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 14),
              child: Text(
                '[필수] ${document.title}',
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ),
        IconButton(
          tooltip: '문서 전문 보기',
          onPressed: onOpen,
          icon: const Icon(Icons.description_outlined),
        ),
      ],
    );
  }
}
