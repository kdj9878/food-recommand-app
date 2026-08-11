import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app/app_constants.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../widgets/section_card.dart';

/// 회원 이름을 변경하는 프로필 변경 화면.
class ProfileEditScreen extends StatefulWidget {
  /// 프로필 변경 화면을 생성
  const ProfileEditScreen({
    required this.userProfile,
    required this.authRepository,
    super.key,
  });

  /// 현재 사용자 프로필.
  final UserProfile userProfile;

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  @override
  State<ProfileEditScreen> createState() => _ProfileEditScreenState();
}

class _ProfileEditScreenState extends State<ProfileEditScreen> {
  static const _maxNameLength = 10;

  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _nameController;
  bool _isSaving = false;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _nameController = TextEditingController(text: widget.userProfile.name);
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
          '프로필 변경',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
          children: [
            SectionCard(
              title: '회원 이름',
              child: TextFormField(
                controller: _nameController,
                inputFormatters: [
                  LengthLimitingTextInputFormatter(_maxNameLength),
                ],
                decoration: const InputDecoration(
                  hintText: '회원 이름을 입력해 주세요',
                  border: OutlineInputBorder(),
                ),
                validator: (value) {
                  if (value == null || value.trim().isEmpty) {
                    return '회원 이름은 필수입니다.';
                  }
                  if (value.trim().length > _maxNameLength) {
                    return '회원 이름은 최대 10글자까지 입력할 수 있습니다.';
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
              onPressed: _isSaving ? null : _saveProfile,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
                disabledBackgroundColor: AppColors.border,
                padding: const EdgeInsets.symmetric(vertical: 15),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
              child: _isSaving
                  ? const SizedBox.square(
                      dimension: 20,
                      child: CircularProgressIndicator.adaptive(strokeWidth: 2),
                    )
                  : const Text(
                      '저장',
                      style: TextStyle(fontWeight: FontWeight.w900),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _saveProfile() async {
    if (!_formKey.currentState!.validate()) {
      return;
    }

    setState(() {
      _isSaving = true;
      _errorMessage = null;
    });

    try {
      final profile = await widget.authRepository.updateProfile(
        UpdateUserProfile(
          name: _nameController.text.trim(),
          gender: widget.userProfile.gender,
          birthYear: widget.userProfile.birthYear,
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
          _isSaving = false;
        });
      }
    }
  }
}
