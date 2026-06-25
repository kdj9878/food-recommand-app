import 'package:flutter/material.dart';

import '../app/app_constants.dart';

/// 로그인이 필요한 기능을 눌렀을 때 표시하는 로그인 안내 모달입니다.
class LoginPromptSheet extends StatelessWidget {
  /// 구글 로그인 버튼 동작을 받는 로그인 안내 모달을 만듭니다.
  const LoginPromptSheet({required this.onGoogleLoginPressed, super.key});

  /// 구글 로그인 버튼을 눌렀을 때 실행할 동작입니다.
  final VoidCallback onGoogleLoginPressed;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 12, 20, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text(
              '로그인이 필요합니다',
              style: TextStyle(fontSize: 20, fontWeight: FontWeight.w900),
            ),
            const SizedBox(height: 8),
            const Text(
              '기능을 사용하려면 로그인해 주세요.',
              style: TextStyle(
                color: AppColors.muted,
                fontSize: 14,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 18),
            OutlinedButton(
              onPressed: onGoogleLoginPressed,
              style: OutlinedButton.styleFrom(
                foregroundColor: AppColors.ink,
                side: const BorderSide(color: AppColors.border),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
                padding: const EdgeInsets.symmetric(vertical: 14),
              ),
              child: const Text(
                'Google로 로그인',
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
