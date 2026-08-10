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
  static const _maleGenderCode = 'M';
  static const _femaleGenderCode = 'F';
  static const _maxNameLength = 10;

  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _nameController;
  String? _selectedGender;
  int? _selectedBirthYear;
  bool _isBirthYearDropdownOpen = false;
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
            const SizedBox(height: 14),
            SectionCard(
              title: '성별',
              subtitle: '선택',
              child: Wrap(
                spacing: 8,
                children: [
                  _GenderChip(
                    label: '남',
                    isSelected: _selectedGender == _maleGenderCode,
                    onSelected: () => _toggleGender(_maleGenderCode),
                  ),
                  _GenderChip(
                    label: '여',
                    isSelected: _selectedGender == _femaleGenderCode,
                    onSelected: () => _toggleGender(_femaleGenderCode),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '출생 연도',
              subtitle: '선택',
              child: _BirthYearDropdown(
                birthYears: _birthYears,
                selectedBirthYear: _selectedBirthYear,
                isOpen: _isBirthYearDropdownOpen,
                onToggle: () {
                  setState(() {
                    _isBirthYearDropdownOpen = !_isBirthYearDropdownOpen;
                  });
                },
                onSelected: (year) {
                  setState(() {
                    _selectedBirthYear = year;
                    _isBirthYearDropdownOpen = false;
                  });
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

  void _toggleGender(String gender) {
    setState(() {
      _selectedGender = _selectedGender == gender ? null : gender;
    });
  }

  static String _limitName(String name) {
    final trimmed = name.trim();
    if (trimmed.length <= _maxNameLength) {
      return trimmed;
    }
    return trimmed.substring(0, _maxNameLength);
  }

  List<int> get _birthYears {
    final currentYear = DateTime.now().year;
    return List.generate(101, (index) => currentYear - index);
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
          gender: _selectedGender,
          birthYear: _selectedBirthYear,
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

class _BirthYearDropdown extends StatelessWidget {
  const _BirthYearDropdown({
    required this.birthYears,
    required this.selectedBirthYear,
    required this.isOpen,
    required this.onToggle,
    required this.onSelected,
  });

  final List<int> birthYears;
  final int? selectedBirthYear;
  final bool isOpen;
  final VoidCallback onToggle;
  final ValueChanged<int?> onSelected;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        InkWell(
          onTap: onToggle,
          borderRadius: BorderRadius.circular(4),
          child: InputDecorator(
            decoration: const InputDecoration(
              border: OutlineInputBorder(),
              contentPadding: EdgeInsets.symmetric(
                horizontal: 12,
                vertical: 14,
              ),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    selectedBirthYear == null
                        ? '출생 연도를 선택해 주세요'
                        : '$selectedBirthYear년',
                    style: TextStyle(
                      color: selectedBirthYear == null
                          ? AppColors.muted
                          : AppColors.ink,
                      fontSize: 16,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                Icon(
                  isOpen
                      ? Icons.keyboard_arrow_up_rounded
                      : Icons.keyboard_arrow_down_rounded,
                ),
              ],
            ),
          ),
        ),
        if (isOpen) ...[
          const SizedBox(height: 6),
          Material(
            color: Colors.white,
            shape: RoundedRectangleBorder(
              side: const BorderSide(color: AppColors.border),
              borderRadius: BorderRadius.circular(8),
            ),
            clipBehavior: Clip.antiAlias,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxHeight: 220),
              child: ListView.separated(
                shrinkWrap: true,
                padding: EdgeInsets.zero,
                itemCount: birthYears.length + 1,
                separatorBuilder: (_, _) =>
                    const Divider(height: 1, color: AppColors.divider),
                itemBuilder: (context, index) {
                  if (index == 0) {
                    return ListTile(
                      dense: true,
                      title: Text(
                        '미선택',
                        style: TextStyle(
                          fontWeight: selectedBirthYear == null
                              ? FontWeight.w900
                              : FontWeight.w600,
                        ),
                      ),
                      trailing: selectedBirthYear == null
                          ? const Icon(Icons.check_rounded, size: 20)
                          : null,
                      onTap: () => onSelected(null),
                    );
                  }

                  final year = birthYears[index - 1];
                  final isSelected = selectedBirthYear == year;

                  return ListTile(
                    dense: true,
                    title: Text(
                      '$year년',
                      style: TextStyle(
                        fontWeight: isSelected
                            ? FontWeight.w900
                            : FontWeight.w600,
                      ),
                    ),
                    trailing: isSelected
                        ? const Icon(Icons.check_rounded, size: 20)
                        : null,
                    onTap: () => onSelected(year),
                  );
                },
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class _GenderChip extends StatelessWidget {
  const _GenderChip({
    required this.label,
    required this.isSelected,
    required this.onSelected,
  });

  final String label;
  final bool isSelected;
  final VoidCallback onSelected;

  @override
  Widget build(BuildContext context) {
    return ChoiceChip(
      label: Text(label),
      selected: isSelected,
      onSelected: (_) => onSelected(),
      showCheckmark: false,
      selectedColor: AppColors.ink,
      backgroundColor: AppColors.background,
      side: BorderSide(color: isSelected ? AppColors.ink : AppColors.border),
      labelStyle: TextStyle(
        color: isSelected ? Colors.white : AppColors.muted,
        fontWeight: FontWeight.w900,
      ),
    );
  }
}
