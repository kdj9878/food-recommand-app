import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../app/app_constants.dart';
import '../models/consent_document.dart';
import '../models/privacy_consent_selection.dart';
import '../repositories/auth_repository.dart';
import '../repositories/privacy_consent_repository.dart';

/// SSO 인증 전에 현재 개인정보 동의 문서를 확인하는 화면.
class PrivacyConsentScreen extends StatefulWidget {
  /// 개인정보 동의 화면 생성.
  const PrivacyConsentScreen({
    required this.consentRepository,
    this.openDocument,
    super.key,
  });

  /// 현재 동의 문서를 조회할 저장소.
  final PrivacyConsentRepository consentRepository;

  /// 테스트 또는 플랫폼별 전문 열기 동작.
  final Future<bool> Function(Uri uri)? openDocument;

  @override
  State<PrivacyConsentScreen> createState() => _PrivacyConsentScreenState();
}

class _PrivacyConsentScreenState extends State<PrivacyConsentScreen> {
  List<ConsentDocument>? _documents;
  final Set<String> _selectedDocumentIds = {};
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _loadDocuments();
  }

  bool get _allSelected {
    final documents = _documents;
    return documents != null &&
        documents.isNotEmpty &&
        documents.every(
          (document) => _selectedDocumentIds.contains(document.id),
        );
  }

  bool get _requiredSelected {
    final documents = _documents;
    return documents != null &&
        documents.any((document) => document.required) &&
        documents
            .where((document) => document.required)
            .every((document) => _selectedDocumentIds.contains(document.id));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text(
          '서비스 이용 동의',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: _buildBody(),
    );
  }

  Widget _buildBody() {
    if (_documents == null && _errorMessage == null) {
      return const Center(child: CircularProgressIndicator.adaptive());
    }
    if (_errorMessage != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(_errorMessage!, textAlign: TextAlign.center),
              const SizedBox(height: 16),
              OutlinedButton(
                onPressed: _loadDocuments,
                child: const Text('다시 시도'),
              ),
            ],
          ),
        ),
      );
    }

    final documents = _documents!;
    return SafeArea(
      child: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(18, 20, 18, 12),
              children: [
                const Text(
                  '서비스 이용을 위해 확인해 주세요',
                  style: TextStyle(fontSize: 22, fontWeight: FontWeight.w900),
                ),
                const SizedBox(height: 8),
                const Text(
                  '선택 항목에 동의하지 않아도 기본 서비스를 이용할 수 있습니다.',
                  style: TextStyle(color: AppColors.muted, height: 1.45),
                ),
                const SizedBox(height: 22),
                _ConsentCheckboxRow(
                  key: const Key('all-consents'),
                  label: '전체 동의',
                  selected: _allSelected,
                  onChanged: (_) => _toggleAll(),
                ),
                const Divider(height: 24, color: AppColors.divider),
                for (final document in documents)
                  _ConsentCheckboxRow(
                    key: Key('consent-${document.id}'),
                    label:
                        '${document.required ? '[필수]' : '[선택]'} ${document.title}',
                    selected: _selectedDocumentIds.contains(document.id),
                    onChanged: (_) => _toggleDocument(document.id),
                    onOpen: () => _openDocument(document),
                  ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(18, 8, 18, 18),
            child: FilledButton(
              key: const Key('continue-with-consents'),
              onPressed: _requiredSelected ? _continue : null,
              style: FilledButton.styleFrom(
                minimumSize: const Size.fromHeight(52),
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
                disabledBackgroundColor: AppColors.border,
              ),
              child: const Text(
                '동의하고 계속하기',
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _loadDocuments() async {
    setState(() {
      _documents = null;
      _errorMessage = null;
      _selectedDocumentIds.clear();
    });
    try {
      final documents = await widget.consentRepository.getConsentDocuments();
      if (!mounted) {
        return;
      }
      if (!documents.any((document) => document.required)) {
        setState(() {
          _errorMessage = '현재 필수 개인정보 동의 문서를 불러올 수 없습니다.';
        });
        return;
      }
      setState(() {
        _documents = documents;
      });
    } on AuthException catch (error) {
      if (mounted) {
        setState(() {
          _errorMessage = error.message;
        });
      }
    }
  }

  void _toggleAll() {
    final documents = _documents!;
    setState(() {
      if (_allSelected) {
        _selectedDocumentIds.clear();
      } else {
        _selectedDocumentIds
          ..clear()
          ..addAll(documents.map((document) => document.id));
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

  void _continue() {
    Navigator.of(context).pop(
      PrivacyConsentSelection(
        documents: List.unmodifiable(_documents!),
        selectedDocumentIds: Set.unmodifiable(_selectedDocumentIds),
      ),
    );
  }
}

class _ConsentCheckboxRow extends StatelessWidget {
  const _ConsentCheckboxRow({
    required this.label,
    required this.selected,
    required this.onChanged,
    this.onOpen,
    super.key,
  });

  final String label;
  final bool selected;
  final ValueChanged<bool?> onChanged;
  final VoidCallback? onOpen;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Checkbox(value: selected, onChanged: onChanged),
        Expanded(
          child: InkWell(
            onTap: () => onChanged(!selected),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 14),
              child: Text(
                label,
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ),
        if (onOpen != null)
          IconButton(
            tooltip: '전문 보기',
            onPressed: onOpen,
            icon: const Icon(Icons.chevron_right_rounded),
          ),
      ],
    );
  }
}
