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
    this.searchButtonKey,
    this.profileButtonKey,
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

  /// 검색 버튼의 실제 화면 위치를 측정할 때 사용할 선택적 키입니다.
  final Key? searchButtonKey;

  /// 프로필 튜토리얼에서 버튼 위치를 측정할 때 사용할 선택적 키입니다.
  final Key? profileButtonKey;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        const Expanded(child: _HeaderTitle()),
        SizedBox(
          key: searchButtonKey,
          width: 48,
          height: 48,
          child: IconButton(
            tooltip: '음식 검색',
            onPressed: onSearchPressed,
            icon: const Icon(Icons.search_rounded),
          ),
        ),
        const SizedBox(width: 8),
        KeyedSubtree(
          key: profileButtonKey,
          child: AuthActionButton(
            userProfile: userProfile,
            onLoginPressed: onLoginPressed,
            onProfilePressed: onProfilePressed,
          ),
        ),
      ],
    );
  }
}

class _HeaderTitle extends StatelessWidget {
  const _HeaderTitle();

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: Alignment.centerLeft,
      child: Image.asset(
        AppAssets.logo,
        height: 46,
        fit: BoxFit.contain,
        semanticLabel: '앱 로고',
      ),
    );
  }
}
