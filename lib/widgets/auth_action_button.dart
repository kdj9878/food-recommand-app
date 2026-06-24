import 'package:flutter/material.dart';

import '../models/user_profile.dart';

/// 로그인 상태에 따라 로그인 버튼 또는 사용자 프로필 이미지를 표시하는 위젯입니다.
class AuthActionButton extends StatelessWidget {
  /// 사용자 상태와 로그인 버튼 동작을 받는 인증 액션 위젯을 만듭니다.
  const AuthActionButton({
    required this.userProfile,
    required this.onLoginPressed,
    required this.onProfilePressed,
    super.key,
  });

  /// 현재 사용자 로그인 상태입니다.
  final UserProfile userProfile;

  /// 비로그인 상태에서 로그인 버튼을 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLoginPressed;

  /// 로그인 상태에서 프로필 이미지를 눌렀을 때 실행할 동작입니다.
  final VoidCallback onProfilePressed;

  @override
  Widget build(BuildContext context) {
    if (!userProfile.isLoggedIn) {
      return SizedBox(
        height: 44,
        child: FilledButton(
          onPressed: onLoginPressed,
          style: FilledButton.styleFrom(
            backgroundColor: Colors.black,
            foregroundColor: Colors.white,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(4),
            ),
            padding: const EdgeInsets.symmetric(horizontal: 18),
          ),
          child: const Text(
            '로그인',
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
      );
    }

    return IconButton(
      onPressed: onProfilePressed,
      tooltip: '프로필 메뉴',
      style: IconButton.styleFrom(
        padding: EdgeInsets.zero,
        tapTargetSize: MaterialTapTargetSize.shrinkWrap,
      ),
      icon: CircleAvatar(
        radius: 22,
        backgroundColor: const Color(0xFFE3DCD1),
        backgroundImage: _profileImage(),
        child: userProfile.profileImageUrl == null
            ? const Icon(
                Icons.person_rounded,
                color: Color(0xFF70675D),
              )
            : null,
      ),
    );
  }

  ImageProvider<Object>? _profileImage() {
    final imageUrl = userProfile.profileImageUrl;
    if (imageUrl == null || imageUrl.isEmpty) {
      return null;
    }
    return NetworkImage(imageUrl);
  }
}
