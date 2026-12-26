import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';

/// 공통 메뉴와 비로그인 사용자의 로그인 버튼을 표시하는 위젯
class AuthActionButton extends StatelessWidget {
  /// 사용자 상태와 로그인 버튼 동작을 받는 인증 액션 위젯을 생성
  const AuthActionButton({
    required this.userProfile,
    required this.onLoginPressed,
    required this.onProfilePressed,
    super.key,
  });

  /// 현재 사용자 로그인 상태.
  final UserProfile userProfile;

  /// 비로그인 상태에서 로그인 버튼을 눌렀을 때 실행할 동작.
  final VoidCallback onLoginPressed;

  /// 로그인 여부와 무관하게 메뉴 아이콘을 눌렀을 때 실행할 동작
  final VoidCallback onProfilePressed;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (!userProfile.isLoggedIn) ...[
          SizedBox(
            height: 44,
            child: FilledButton(
              onPressed: onLoginPressed,
              style: FilledButton.styleFrom(
                backgroundColor: Colors.black,
                foregroundColor: Colors.white,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
                padding: const EdgeInsets.symmetric(horizontal: 18),
              ),
              child: Text(
                context.l10n.login,
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
            ),
          ),
          const SizedBox(width: 8),
        ],
        SizedBox(
          width: 48,
          height: 48,
          child: IconButton(
            onPressed: onProfilePressed,
            tooltip: userProfile.isLoggedIn
                ? context.l10n.profileMenu
                : context.l10n.menu,
            icon: const Icon(Icons.menu_rounded, color: AppColors.ink),
          ),
        ),
      ],
    );
  }
}
