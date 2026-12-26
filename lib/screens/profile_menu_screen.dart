import '../l10n/l10n.dart';
import '../widgets/language_selector.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../widgets/feature_coach_overlay.dart';

/// 로그인 여부에 따라 공개 메뉴와 계정 메뉴를 표시하는 화면
class ProfileMenuScreen extends StatefulWidget {
  /// 메뉴별 동작을 받는 프로필 화면을 생성
  const ProfileMenuScreen({
    required this.userProfile,
    required this.onSettingsPressed,
    required this.onLogoutPressed,
    required this.onReleaseNotesPressed,
    this.onCrashlyticsTestPressed,
    this.showSettingsTutorial = false,
    super.key,
  });

  /// 계정 메뉴 표시 여부를 결정하는 로그인 상태
  final UserProfile userProfile;

  /// 설정 메뉴를 눌렀을 때 실행할 동작.
  final VoidCallback onSettingsPressed;

  /// 업데이트 내역 메뉴를 눌렀을 때 실행할 동작
  final VoidCallback onReleaseNotesPressed;

  /// 로그아웃 메뉴를 눌렀을 때 실행할 동작.
  final VoidCallback onLogoutPressed;

  /// 개발·내부 테스트 빌드의 수동 충돌 메뉴를 눌렀을 때 호출
  final VoidCallback? onCrashlyticsTestPressed;

  /// 추천 조건 설정 메뉴 안내 표시 여부
  final bool showSettingsTutorial;

  @override
  State<ProfileMenuScreen> createState() => _ProfileMenuScreenState();
}

class _ProfileMenuScreenState extends State<ProfileMenuScreen> {
  Rect? _settingsRect;
  late bool _showSettingsTutorial;

  @override
  void initState() {
    super.initState();
    _showSettingsTutorial = widget.showSettingsTutorial;
  }

  @override
  void didUpdateWidget(covariant ProfileMenuScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.showSettingsTutorial != widget.showSettingsTutorial) {
      _showSettingsTutorial = widget.showSettingsTutorial;
    }
  }

  @override
  Widget build(BuildContext context) {
    return FeatureCoachOverlay(
      isVisible: _showSettingsTutorial && widget.userProfile.isLoggedIn,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _settingsRect ??
          Rect.fromLTWH(20, size.height - 190, size.width - 40, 56),
      message: context.l10n.menuSettingsTutorial,
      instruction: context.l10n.menuSettingsInstruction,
      onSkip: _openSettings,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          actions: const [LanguageSelector(compact: true)],
          backgroundColor: AppColors.background,
          elevation: 0,
          title: Text(
            context.l10n.menu,
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: SingleChildScrollView(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (widget.userProfile.isLoggedIn)
                  CoachSpotlightTarget(
                    onRectChanged: (rect) {
                      if (mounted && _settingsRect != rect) {
                        setState(() => _settingsRect = rect);
                      }
                    },
                    child: _ProfileMenuItem(
                      label: context.l10n.settings,
                      icon: Icons.settings_rounded,
                      onPressed: _openSettings,
                    ),
                  ),
                _ProfileMenuItem(
                  label: context.l10n.releaseNotes,
                  icon: Icons.history_rounded,
                  onPressed: widget.onReleaseNotesPressed,
                ),
                if (widget.onCrashlyticsTestPressed case final onPressed?)
                  _ProfileMenuItem(
                    label: context.l10n.crashTest,
                    icon: Icons.warning_amber_rounded,
                    onPressed: onPressed,
                  ),
                if (widget.userProfile.isLoggedIn)
                  _ProfileMenuItem(
                    label: context.l10n.logout,
                    icon: Icons.logout_rounded,
                    onPressed: widget.onLogoutPressed,
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _openSettings() {
    if (_showSettingsTutorial) {
      setState(() {
        _showSettingsTutorial = false;
      });
    }
    widget.onSettingsPressed();
  }
}

class _ProfileMenuItem extends StatelessWidget {
  const _ProfileMenuItem({
    required this.label,
    required this.icon,
    required this.onPressed,
  });

  final String label;
  final IconData icon;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: Icon(icon, color: AppColors.ink),
      title: Text(
        label,
        style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
      ),
      onTap: onPressed,
    );
  }
}
