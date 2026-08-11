import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app/app_constants.dart';
import '../models/sign_up_profile.dart';
import '../models/sso_account.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../widgets/section_card.dart';

/// 신규 SSO 계정의 회원가입 정보를 입력하는 화면.
class SignUpScreen extends StatefulWidget {
  /// 회원가입 화면을 생성
  const SignUpScreen({
    required this.account,
    required this.authRepository,
    required this.requiredConsentDocumentIds,
    super.key,
  });

  /// 가입할 SSO 계정.
  final SsoAccount account;

  /// 회원가입 요청을 처리할 인증 저장소.
  final AuthRepository authRepository;

  /// 가입 요청에 전달할 현재 필수 개인정보 문서 ID 목록.
  final List<String> requiredConsentDocumentIds;

  @override
  State<SignUpScreen> createState() => _SignUpScreenState();
}

class _SignUpScreenState extends State<SignUpScreen> {
  static const _maxNameLength = 10;

  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _nameController;
  bool _isSubmitting = false;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _nameController = TextEditingController(
      text: _limitName(widget.account.displayName ?? ''),
    );
  }

  @override
  void dispose() {
    _nameController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        elevation: 0,
        title: const Text(
          '회원가입',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
          children: [
            SectionCard(
              title: '이름',
              child: TextFormField(
                controller: _nameController,
                textInputAction: TextInputAction.done,
                inputFormatters: [
                  LengthLimitingTextInputFormatter(_maxNameLength),
                ],
                decoration: const InputDecoration(
                  hintText: '이름을 입력해 주세요',
                  border: OutlineInputBorder(),
                ),
                validator: (value) {
                  if (value == null || value.trim().isEmpty) {
                    return '이름은 필수입니다.';
                  }
                  if (value.trim().length > _maxNameLength) {
                    return '이름은 최대 10글자까지 입력할 수 있습니다.';
                  }
                  return null;
                },
              ),
            ),
            if (_errorMessage != null) ...[
              const SizedBox(height: 14),
              Text(
                _errorMessage!,
                style: const TextStyle(
                  color: AppColors.accentDark,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
            const SizedBox(height: 22),
            FilledButton(
              onPressed: _isSubmitting ? null : _submit,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
                disabledBackgroundColor: AppColors.border,
                padding: const EdgeInsets.symmetric(vertical: 15),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
              child: _isSubmitting
                  ? const SizedBox.square(
                      dimension: 20,
                      child: CircularProgressIndicator.adaptive(strokeWidth: 2),
                    )
                  : const Text(
                      '가입하기',
                      style: TextStyle(fontWeight: FontWeight.w900),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  static String _limitName(String name) {
    final trimmed = name.trim();
    if (trimmed.length <= _maxNameLength) {
      return trimmed;
    }
    return trimmed.substring(0, _maxNameLength);
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) {
      return;
    }

    setState(() {
      _isSubmitting = true;
      _errorMessage = null;
    });

    try {
      final profile = await widget.authRepository.signUp(
        SignUpProfile(
          account: widget.account,
          name: _nameController.text.trim(),
          requiredConsentDocumentIds: widget.requiredConsentDocumentIds,
        ),
      );
      if (!mounted) {
        return;
      }
      Navigator.of(context).pop<UserProfile>(profile);
    } on AuthException catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _errorMessage = error.message;
      });
    } finally {
      if (mounted) {
        setState(() {
          _isSubmitting = false;
        });
      }
    }
  }
}
