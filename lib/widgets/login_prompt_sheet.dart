import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:sign_in_with_apple/sign_in_with_apple.dart';
import 'package:url_launcher/url_launcher.dart';

import '../app/app_constants.dart';
import '../models/auth_provider.dart';
import '../models/consent_document.dart';
import '../models/consent_type.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/privacy_consent_repository.dart';

/// 로그인이 필요한 기능을 눌렀을 때 표시하는 로그인 안내 모달.
class LoginPromptSheet extends StatefulWidget {
  /// SSO 로그인 버튼 동작을 받는 로그인 안내 모달을 생성
  const LoginPromptSheet({
    required this.onProviderPressed,
    required this.consentRepository,
    this.providers,
    this.openDocument,
    super.key,
  });

  /// 표시할 SSO 인증 제공자 목록.
  final List<AuthProvider>? providers;

  /// SSO 로그인 버튼을 눌렀을 때 실행할 인증 동작.
  ///
  /// 로그인이 완료되면 회원 프로필, 취소되거나 실패하면 `null`을 반환.
  final Future<UserProfile?> Function(AuthProvider provider) onProviderPressed;

  /// 현재 동의 문서를 조회할 저장소.
  final PrivacyConsentRepository consentRepository;

  /// 테스트 또는 플랫폼별 문서 전문 열기 동작.
  final Future<bool> Function(Uri uri)? openDocument;

  @override
  State<LoginPromptSheet> createState() => _LoginPromptSheetState();
}

class _LoginPromptSheetState extends State<LoginPromptSheet> {
  AuthProvider? _activeProvider;

  @override
  Widget build(BuildContext context) {
    final availableProviders =
        widget.providers ??
        AuthProvider.availableFor(Theme.of(context).platform);
    return PopScope(
      canPop: _activeProvider == null,
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 12, 20, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const Text(
                '로그인이 필요합니다',
                style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900),
              ),
              const SizedBox(height: 8),
              InkWell(
                key: const ValueKey('loginConsentDocumentsButton'),
                onTap: _activeProvider == null
                    ? () => _showConsentDocuments(context)
                    : null,
                child: Text.rich(
                  TextSpan(
                    style: const TextStyle(
                      color: AppColors.muted,
                      fontSize: 13,
                      height: 1.45,
                    ),
                    children: [
                      const TextSpan(text: '로그인하면 '),
                      TextSpan(
                        text: '메추리 이용약관',
                        style: TextStyle(
                          color: Theme.of(context).colorScheme.primary,
                        ),
                      ),
                      const TextSpan(text: '에 동의하고 '),
                      TextSpan(
                        text: '개인정보 처리방침',
                        style: TextStyle(
                          color: Theme.of(context).colorScheme.primary,
                        ),
                      ),
                      const TextSpan(text: '을 확인한 것으로 봅니다.'),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 18),
              if (_activeProvider case final provider?) ...[
                const LinearProgressIndicator(
                  key: ValueKey('loginProgressIndicator'),
                ),
                const SizedBox(height: 10),
                Text(
                  '${provider.label} 로그인 처리 중입니다.',
                  key: const ValueKey('loginProgressMessage'),
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    color: AppColors.muted,
                    fontSize: 13,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 14),
              ],
              for (final provider in availableProviders) ...[
                IgnorePointer(
                  ignoring: _activeProvider != null,
                  child: AnimatedOpacity(
                    duration: const Duration(milliseconds: 150),
                    opacity: _activeProvider == null ? 1 : 0.55,
                    child: _ProviderLoginButton(
                      provider: provider,
                      onPressed: () => _handleProviderPressed(provider),
                    ),
                  ),
                ),
                const SizedBox(height: 10),
              ],
              TextButton(
                key: const ValueKey('guestContinueButton'),
                onPressed: _activeProvider == null
                    ? () => Navigator.of(context).pop()
                    : null,
                style: TextButton.styleFrom(
                  foregroundColor: AppColors.muted,
                  textStyle: const TextStyle(fontSize: 13),
                ),
                child: const Text('게스트로 계속하기'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _handleProviderPressed(AuthProvider provider) async {
    if (_activeProvider != null) {
      return;
    }
    setState(() => _activeProvider = provider);

    UserProfile? profile;
    try {
      profile = await widget.onProviderPressed(provider);
    } finally {
      if (mounted && profile == null) {
        setState(() => _activeProvider = null);
      }
    }
    if (!mounted) {
      return;
    }
    if (profile != null) {
      setState(() => _activeProvider = null);
      Navigator.of(context).pop(profile);
      return;
    }
  }

  Future<void> _showConsentDocuments(BuildContext context) async {
    try {
      final documents = (await widget.consentRepository.getConsentDocuments())
          .where((document) => document.required)
          .toList(growable: false);
      final documentTypes = documents.map((document) => document.type).toSet();
      if (!documentTypes.contains(ConsentType.serviceTerms) ||
          !documentTypes.contains(ConsentType.privacyProcessing)) {
        // 로그인 고지에 명시한 약관과 개인정보 문서의 부분 노출 방지
        throw const AuthException('현재 필수 확인 문서가 없습니다.');
      }
      if (!context.mounted) {
        return;
      }
      await showModalBottomSheet<void>(
        context: context,
        showDragHandle: true,
        isScrollControlled: true,
        builder: (sheetContext) => ConstrainedBox(
          key: const ValueKey('loginConsentDocumentsSheet'),
          constraints: BoxConstraints(
            maxHeight: MediaQuery.sizeOf(sheetContext).height * 0.8,
          ),
          child: SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Padding(
                    padding: EdgeInsets.fromLTRB(20, 4, 20, 12),
                    child: Text(
                      '약관 및 개인정보 문서',
                      style: TextStyle(
                        fontSize: 20,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                  ),
                  const Divider(height: 1),
                  Flexible(
                    child: ListView.builder(
                      key: const ValueKey('loginConsentDocumentList'),
                      shrinkWrap: true,
                      itemCount: documents.length,
                      itemBuilder: (context, index) {
                        final document = documents[index];
                        return ListTile(
                          key: ValueKey('loginConsentDocument-${document.id}'),
                          title: Text(
                            document.title,
                            style: const TextStyle(fontWeight: FontWeight.w800),
                          ),
                          subtitle: Text(_formattedEffectiveAt(document)),
                          trailing: const Icon(Icons.description_outlined),
                          onTap: () => _openDocument(sheetContext, document),
                        );
                      },
                    ),
                  ),
                  const Divider(height: 1),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(20, 12, 20, 0),
                    child: OutlinedButton(
                      onPressed: () => Navigator.of(sheetContext).pop(),
                      style: OutlinedButton.styleFrom(
                        minimumSize: const Size.fromHeight(48),
                      ),
                      child: const Text('닫기'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    } on AuthException {
      if (context.mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('동의 문서를 불러오지 못했습니다.')));
      }
    }
  }

  Future<void> _openDocument(
    BuildContext context,
    ConsentDocument document,
  ) async {
    final bool opened;
    try {
      final opener = widget.openDocument;
      opened = opener == null
          ? await launchUrl(document.contentUrl)
          : await opener(document.contentUrl);
    } on PlatformException {
      // URL 실행 채널 실패를 사용자 안내 가능한 열기 실패로 변환
      if (context.mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(const SnackBar(content: Text('문서 전문을 열 수 없습니다.')));
      }
      return;
    }
    if (!opened && context.mounted) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('문서 전문을 열 수 없습니다.')));
    }
  }

  String _formattedEffectiveAt(ConsentDocument document) {
    final date = document.effectiveAt.toLocal();
    return '최종 개정일 ${date.year}. ${date.month}. ${date.day}.';
  }
}

class _ProviderLoginButton extends StatelessWidget {
  const _ProviderLoginButton({required this.provider, required this.onPressed});

  final AuthProvider provider;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return TextButton(
      key: ValueKey('${provider.id}LoginButton'),
      onPressed: onPressed,
      style: TextButton.styleFrom(
        foregroundColor: Colors.black,
        backgroundColor: Colors.white,
        minimumSize: const Size.fromHeight(50),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
      ),
      child: Row(
        children: [
          ExcludeSemantics(
            child: SizedBox(
              width: 20,
              height: 20,
              child: provider.id == AuthProvider.apple.id
                  ? CustomPaint(painter: AppleLogoPainter(color: Colors.black))
                  : Center(child: provider.icon),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              '${provider.label}로 계속하기',
              textAlign: TextAlign.center,
              style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w500),
            ),
          ),
          const SizedBox(width: 32),
        ],
      ),
    );
  }
}
