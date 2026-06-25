import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/recommendation_preferences.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/settings_repository.dart';
import '../widgets/section_card.dart';
import 'profile_edit_screen.dart';

/// 사용자의 추천 선호도와 계정 메뉴를 표시하는 설정 화면입니다.
class SettingsScreen extends StatefulWidget {
  /// 설정 화면을 만듭니다.
  const SettingsScreen({required this.settingsRepository, super.key});

  /// 설정 화면 옵션을 제공하는 저장소입니다.
  final SettingsRepository settingsRepository;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final Set<String> _selectedCountries = {'한식'};
  final Set<String> _selectedCategories = {'국물'};
  late final RecommendationPreferences _preferences;

  @override
  void initState() {
    super.initState();
    _preferences = widget.settingsRepository.getRecommendationPreferences();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        elevation: 0,
        title: const Text('설정', style: TextStyle(fontWeight: FontWeight.w900)),
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
        children: [
          SectionCard(
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.person_rounded),
              title: const Text(
                '프로필 변경',
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: _openProfileEditScreen,
            ),
          ),
          const SizedBox(height: 14),
          SectionCard(
            title: '추천받을 음식의 나라',
            child: _OptionWrap(
              options: _preferences.countries,
              selectedOptions: _selectedCountries,
              onSelected: (option) => _toggleOption(_selectedCountries, option),
            ),
          ),
          const SizedBox(height: 14),
          SectionCard(
            title: '추천받을 음식의 카테고리',
            child: _OptionWrap(
              options: _preferences.categories,
              selectedOptions: _selectedCategories,
              onSelected: (option) =>
                  _toggleOption(_selectedCategories, option),
            ),
          ),
          const SizedBox(height: 14),
          SectionCard(
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(
                Icons.no_accounts_rounded,
                color: AppColors.accent,
              ),
              title: const Text(
                '회원 탈퇴',
                style: TextStyle(
                  color: AppColors.accent,
                  fontWeight: FontWeight.w900,
                ),
              ),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: _showPreparingMessage,
            ),
          ),
        ],
      ),
    );
  }

  void _toggleOption(Set<String> selectedOptions, String option) {
    setState(() {
      if (!selectedOptions.remove(option)) {
        selectedOptions.add(option);
      }
    });
  }

  void _openProfileEditScreen() {
    Navigator.of(
      context,
    ).push(createSlidePageRoute<void>(const ProfileEditScreen()));
  }

  void _showPreparingMessage() {
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('아직 준비 중입니다.')));
  }
}

class _OptionWrap extends StatelessWidget {
  const _OptionWrap({
    required this.options,
    required this.selectedOptions,
    required this.onSelected,
  });

  final List<String> options;
  final Set<String> selectedOptions;
  final ValueChanged<String> onSelected;

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        for (final option in options)
          FilterChip(
            label: Text(option),
            selected: selectedOptions.contains(option),
            onSelected: (_) => onSelected(option),
            showCheckmark: false,
            selectedColor: AppColors.ink,
            backgroundColor: AppColors.background,
            side: BorderSide(
              color: selectedOptions.contains(option)
                  ? AppColors.ink
                  : AppColors.border,
            ),
            labelStyle: TextStyle(
              color: selectedOptions.contains(option)
                  ? Colors.white
                  : AppColors.muted,
              fontWeight: FontWeight.w800,
            ),
          ),
      ],
    );
  }
}
