import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import 'auth_action_button.dart';

/// 추천 메인 화면의 제목, 검색 버튼, 인증 액션을 표시하는 상단 헤더입니다.
class RecommendationHeader extends StatelessWidget {
  /// 사용자 상태와 상단 버튼 동작을 받는 추천 화면 헤더를 만듭니다.
  const RecommendationHeader({
    required this.userProfile,
    required this.onSearchPressed,
    required this.onLoginPressed,
    required this.onProfilePressed,
    super.key,
  });

  /// 상단 인증 영역에 표시할 사용자 상태입니다.
  final UserProfile userProfile;

  /// 검색 버튼을 눌렀을 때 실행할 동작입니다.
  final VoidCallback onSearchPressed;

  /// 로그인 버튼을 눌렀을 때 실행할 동작입니다.
  final VoidCallback onLoginPressed;

  /// 프로필 버튼을 눌렀을 때 실행할 동작입니다.
  final VoidCallback onProfilePressed;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        const Expanded(child: _HeaderTitle()),
        IconButton(
          tooltip: '음식 검색',
          onPressed: onSearchPressed,
          icon: const Icon(Icons.search_rounded),
        ),
        const SizedBox(width: 8),
        AuthActionButton(
          userProfile: userProfile,
          onLoginPressed: onLoginPressed,
          onProfilePressed: onProfilePressed,
        ),
      ],
    );
  }
}

class _HeaderTitle extends StatelessWidget {
  const _HeaderTitle();

  @override
  Widget build(BuildContext context) {
    return const Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          AppStrings.recommendationLabel,
          style: TextStyle(
            color: AppColors.accentDark,
            fontWeight: FontWeight.w800,
          ),
        ),
        SizedBox(height: 4),
        Text(
          AppStrings.title,
          style: TextStyle(
            fontSize: 30,
            height: 1.08,
            fontWeight: FontWeight.w900,
          ),
        ),
      ],
    );
  }
}
