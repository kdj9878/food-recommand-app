import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';

/// 로그인 사용자의 프로필 정보와 메뉴 항목을 표시하는 하단 메뉴입니다.
class ProfileMenuSheet extends StatelessWidget {
  /// 사용자 정보와 메뉴별 동작을 받는 프로필 메뉴를 만듭니다.
  const ProfileMenuSheet({
    required this.userProfile,
    required this.onLikedFoodsPressed,
    required this.onSettingsPressed,
    required this.onBugReportPressed,
    required this.onLogoutPressed,
    this.onCrashlyticsTestPressed,
    super.key,
  });

  /// 메뉴 상단에 표시할 사용자 정보입니다.
  final UserProfile userProfile;

  /// 좋아요 한 음식 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLikedFoodsPressed;

  /// 설정 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onSettingsPressed;

  /// 버그 리포트 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onBugReportPressed;

  /// 로그아웃 메뉴를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLogoutPressed;

  /// Debug 빌드에서 Crashlytics 테스트 충돌을 실행할 때 호출됩니다.
  final VoidCallback? onCrashlyticsTestPressed;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      top: false,
      child: SingleChildScrollView(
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
                      userProfile.name,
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
                onPressed: onLikedFoodsPressed,
              ),
              _ProfileMenuItem(
                label: '설정',
                icon: Icons.settings_rounded,
                onPressed: onSettingsPressed,
              ),
              _ProfileMenuItem(
                label: '버그 리포트',
                icon: Icons.bug_report_rounded,
                onPressed: onBugReportPressed,
              ),
              if (onCrashlyticsTestPressed case final onPressed?)
                _ProfileMenuItem(
                  label: 'Crashlytics 테스트',
                  icon: Icons.warning_amber_rounded,
                  onPressed: onPressed,
                ),
              _ProfileMenuItem(
                label: '로그아웃',
                icon: Icons.logout_rounded,
                onPressed: onLogoutPressed,
              ),
            ],
          ),
        ),
      ),
    );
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
