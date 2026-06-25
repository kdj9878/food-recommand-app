import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../widgets/section_card.dart';

/// 회원 이름, 성별, 출생 연도를 변경하는 프로필 변경 화면입니다.
class ProfileEditScreen extends StatefulWidget {
  /// 프로필 변경 화면을 만듭니다.
  const ProfileEditScreen({super.key});

  @override
  State<ProfileEditScreen> createState() => _ProfileEditScreenState();
}

class _ProfileEditScreenState extends State<ProfileEditScreen> {
  final _formKey = GlobalKey<FormState>();
  final _nameController = TextEditingController(text: '회원 이름');
  bool _hasCustomProfileImage = false;
  String? _selectedGender;
  int? _selectedBirthYear;
  bool _isBirthYearDropdownOpen = false;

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
              title: '프로필 이미지',
              subtitle: '선택 입력',
              child: _ProfileImageEditor(
                hasCustomImage: _hasCustomProfileImage,
                onChangePressed: _changeProfileImage,
                onClearPressed: _clearProfileImage,
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '회원 이름',
              child: TextFormField(
                controller: _nameController,
                decoration: const InputDecoration(
                  hintText: '회원 이름을 입력해 주세요',
                  border: OutlineInputBorder(),
                ),
                validator: (value) {
                  if (value == null || value.trim().isEmpty) {
                    return '회원 이름은 필수입니다.';
                  }
                  return null;
                },
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '회원 성별',
              subtitle: '선택 입력',
              child: Wrap(
                spacing: 8,
                children: [
                  _GenderChip(
                    label: '남',
                    isSelected: _selectedGender == '남',
                    onSelected: () => _toggleGender('남'),
                  ),
                  _GenderChip(
                    label: '여',
                    isSelected: _selectedGender == '여',
                    onSelected: () => _toggleGender('여'),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '출생 연도',
              subtitle: '선택 입력',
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
            const SizedBox(height: 22),
            FilledButton(
              onPressed: _saveProfile,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(vertical: 15),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
              child: const Text(
                '저장',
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

  void _changeProfileImage() {
    setState(() {
      _hasCustomProfileImage = true;
    });
  }

  void _clearProfileImage() {
    setState(() {
      _hasCustomProfileImage = false;
    });
  }

  List<int> get _birthYears {
    final currentYear = DateTime.now().year;
    return List.generate(101, (index) => currentYear - index);
  }

  void _saveProfile() {
    if (!_formKey.currentState!.validate()) {
      return;
    }

    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('프로필 변경 내용은 저장 준비 중입니다.')));
  }
}

class _ProfileImageEditor extends StatelessWidget {
  const _ProfileImageEditor({
    required this.hasCustomImage,
    required this.onChangePressed,
    required this.onClearPressed,
  });

  final bool hasCustomImage;
  final VoidCallback onChangePressed;
  final VoidCallback onClearPressed;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        CircleAvatar(
          radius: 34,
          backgroundColor: hasCustomImage ? AppColors.accent : AppColors.border,
          child: Icon(
            hasCustomImage ? Icons.face_rounded : Icons.person_rounded,
            color: hasCustomImage ? Colors.white : AppColors.muted,
            size: 40,
          ),
        ),
        const SizedBox(width: 14),
        Expanded(
          child: Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton.tonal(
                onPressed: onChangePressed,
                child: const Text(
                  '이미지 변경',
                  style: TextStyle(fontWeight: FontWeight.w900),
                ),
              ),
              OutlinedButton(
                onPressed: hasCustomImage ? onClearPressed : null,
                child: const Text(
                  '기본 이미지로 변경',
                  style: TextStyle(fontWeight: FontWeight.w900),
                ),
              ),
            ],
          ),
        ),
      ],
    );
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
          DecoratedBox(
            decoration: BoxDecoration(
              color: Colors.white,
              border: Border.all(color: AppColors.border),
              borderRadius: BorderRadius.circular(8),
            ),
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
