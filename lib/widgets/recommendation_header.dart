import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import 'auth_action_button.dart';
import 'feature_coach_overlay.dart';

/// 추천 메인 화면의 제목, 검색 버튼, 인증 액션을 표시하는 상단 헤더.
class RecommendationHeader extends StatelessWidget {
  /// 사용자 상태와 상단 버튼 동작을 받는 추천 화면 헤더를 생성
  const RecommendationHeader({
    required this.userProfile,
    required this.onLikedFoodsPressed,
    required this.onSearchPressed,
    required this.onLoginPressed,
    required this.onProfilePressed,
    this.onSearchRectChanged,
    this.onLikedFoodsRectChanged,
    this.onProfileRectChanged,
    super.key,
  });

  /// 상단 인증 영역에 표시할 사용자 상태.
  final UserProfile userProfile;

  /// 좋아요 한 음식 버튼을 눌렀을 때 실행할 동작.
  final VoidCallback onLikedFoodsPressed;

  /// 검색 버튼을 눌렀을 때 실행할 동작.
  final VoidCallback onSearchPressed;

  /// 로그인 버튼을 눌렀을 때 실행할 동작.
  final VoidCallback onLoginPressed;

  /// 로그인 여부와 무관하게 공통 메뉴를 여는 동작
  final VoidCallback onProfilePressed;

  /// 검색 버튼의 화면 좌표가 변경될 때 실행할 콜백
  final ValueChanged<Rect>? onSearchRectChanged;

  /// 좋아요 음식 버튼의 화면 좌표가 변경될 때 실행할 콜백
  final ValueChanged<Rect>? onLikedFoodsRectChanged;

  /// 프로필 버튼의 화면 좌표가 변경될 때 실행할 콜백
  final ValueChanged<Rect>? onProfileRectChanged;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        const Expanded(child: _HeaderTitle()),
        if (userProfile.isLoggedIn) ...[
          CoachSpotlightTarget(
            onRectChanged: onLikedFoodsRectChanged ?? (_) {},
            child: SizedBox(
              width: 48,
              height: 48,
              child: IconButton(
                tooltip: context.l10n.likedFoods,
                onPressed: onLikedFoodsPressed,
                icon: const Icon(Icons.favorite_rounded),
              ),
            ),
          ),
          const SizedBox(width: 8),
        ],
        CoachSpotlightTarget(
          onRectChanged: onSearchRectChanged ?? (_) {},
          child: SizedBox(
            width: 48,
            height: 48,
            child: IconButton(
              tooltip: context.l10n.foodSearch,
              onPressed: onSearchPressed,
              icon: const Icon(Icons.search_rounded),
            ),
          ),
        ),
        const SizedBox(width: 8),
        CoachSpotlightTarget(
          onRectChanged: onProfileRectChanged ?? (_) {},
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
        semanticLabel: context.l10n.appLogo,
      ),
    );
  }
}
