import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../widgets/feature_coach_overlay.dart';

/// 로그인 사용자의 프로필 정보와 메뉴 항목을 표시하는 화면입니다.
class ProfileMenuScreen extends StatefulWidget {
  /// 사용자 정보와 메뉴별 동작을 받는 프로필 화면을 만듭니다.
  const ProfileMenuScreen({
    required this.userProfile,
    required this.onLikedFoodsPressed,
    required this.onSettingsPressed,
    required this.onLogoutPressed,
    this.onCrashlyticsTestPressed,
    this.showSettingsTutorial = false,
    super.key,
  });

  /// 메뉴 상단에 표시할 사용자 정보입니다.
  final UserProfile userProfile;

  /// 좋아요 한 음식 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLikedFoodsPressed;

  /// 설정 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onSettingsPressed;

  /// 로그아웃 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLogoutPressed;

  /// Debug 빌드에서 Crashlytics 테스트 충돌을 실행할 때 호출됩니다.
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
      isVisible: _showSettingsTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _settingsRect ??
          Rect.fromLTWH(20, size.height - 190, size.width - 40, 56),
      message: '설정 버튼을 눌러주세요',
      instruction: '추천 리스트 설정 메뉴로 이동합니다.',
      onSkip: _openSettings,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: const Text(
            '프로필',
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: SingleChildScrollView(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  children: [
                    CircleAvatar(
                      radius: 28,
                      backgroundColor: AppColors.border,
                      child: const Icon(
                        Icons.person_rounded,
                        color: AppColors.muted,
                        size: 34,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Text(
                        widget.userProfile.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          fontSize: 19,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 16),
                _ProfileMenuItem(
                  label: '좋아요 한 음식',
                  icon: Icons.favorite_rounded,
                  onPressed: widget.onLikedFoodsPressed,
                ),
                CoachSpotlightTarget(
                  onRectChanged: (rect) {
                    if (mounted && _settingsRect != rect) {
                      setState(() => _settingsRect = rect);
                    }
                  },
                  child: _ProfileMenuItem(
                    label: '설정',
                    icon: Icons.settings_rounded,
                    onPressed: _openSettings,
                  ),
                ),
                if (widget.onCrashlyticsTestPressed case final onPressed?)
                  _ProfileMenuItem(
                    label: 'Crashlytics 테스트',
                    icon: Icons.warning_amber_rounded,
                    onPressed: onPressed,
                  ),
                _ProfileMenuItem(
                  label: '로그아웃',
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
