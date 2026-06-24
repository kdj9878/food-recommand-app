import 'package:flutter/material.dart';

import '../models/recommendation_preferences.dart';
import '../repositories/settings_repository.dart';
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
      backgroundColor: const Color(0xFFF7F2EA),
      appBar: AppBar(
        backgroundColor: const Color(0xFFF7F2EA),
        elevation: 0,
        title: const Text('설정', style: TextStyle(fontWeight: FontWeight.w900)),
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
        children: [
          _SettingsSection(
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
          _SettingsSection(
            title: '추천받을 음식의 나라',
            child: _OptionWrap(
              options: _preferences.countries,
              selectedOptions: _selectedCountries,
              onSelected: (option) => _toggleOption(_selectedCountries, option),
            ),
          ),
          const SizedBox(height: 14),
          _SettingsSection(
            title: '추천받을 음식의 카테고리',
            child: _OptionWrap(
              options: _preferences.categories,
              selectedOptions: _selectedCategories,
              onSelected: (option) =>
                  _toggleOption(_selectedCategories, option),
            ),
          ),
          const SizedBox(height: 14),
          _SettingsSection(
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(
                Icons.no_accounts_rounded,
                color: Color(0xFFE3522F),
              ),
              title: const Text(
                '회원 탈퇴',
                style: TextStyle(
                  color: Color(0xFFE3522F),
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
    Navigator.of(context).push(_createProfileEditRoute());
  }

  Route<void> _createProfileEditRoute() {
    return PageRouteBuilder<void>(
      pageBuilder: (_, _, _) => const ProfileEditScreen(),
      transitionsBuilder: (_, animation, _, child) {
        final offsetAnimation =
            Tween<Offset>(begin: const Offset(1, 0), end: Offset.zero).animate(
              CurvedAnimation(parent: animation, curve: Curves.easeOutCubic),
            );

        return SlideTransition(position: offsetAnimation, child: child);
      },
    );
  }

  void _showPreparingMessage() {
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('아직 준비 중입니다.')));
  }
}

class _SettingsSection extends StatelessWidget {
  const _SettingsSection({required this.child, this.title});

  final String? title;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: const Color(0xFFE3DCD1)),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (title != null) ...[
              Text(
                title!,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 12),
            ],
            child,
          ],
        ),
      ),
    );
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
            selectedColor: const Color(0xFF211F1B),
            backgroundColor: const Color(0xFFF7F2EA),
            side: BorderSide(
              color: selectedOptions.contains(option)
                  ? const Color(0xFF211F1B)
                  : const Color(0xFFE3DCD1),
            ),
            labelStyle: TextStyle(
              color: selectedOptions.contains(option)
                  ? Colors.white
                  : const Color(0xFF70675D),
              fontWeight: FontWeight.w800,
            ),
          ),
      ],
    );
  }
}
