import 'package:flutter/material.dart';

import '../models/auth_provider.dart';
import '../models/user_profile.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../screens/recommendation_list_settings_screen.dart';
import '../screens/sign_up_screen.dart';

/// SSO 로그인, 신규 회원가입, 에러 표시를 포함한 인증 화면 흐름을 실행합니다.
class AuthFlow {
  /// 인증 화면 흐름을 만듭니다.
  const AuthFlow({required this.authRepository, required this.foodRepository});

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 추천 음식 옵션을 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// SSO provider 로그인 결과에 따라 로그인 또는 회원가입 화면을 진행합니다.
  Future<UserProfile?> signInWithProvider(
    BuildContext context,
    AuthProvider provider,
  ) async {
    try {
      final session = await authRepository.signInWithProvider(provider);
      if (!context.mounted) {
        return null;
      }

      if (session.isRegistered) {
        return session.userProfile ?? const UserProfile.signedIn(name: '회원');
      }

      final profile = await Navigator.of(context).push<UserProfile>(
        createSlidePageRoute<UserProfile>(
          SignUpScreen(
            account: session.account,
            authRepository: authRepository,
          ),
        ),
      );
      if (!context.mounted || profile == null) {
        return null;
      }

      final savedRecommendationSettings = await Navigator.of(context)
          .push<bool>(
            createSlidePageRoute<bool>(
              RecommendationListSettingsScreen(
                foodRepository: foodRepository,
                authRepository: authRepository,
              ),
            ),
          );
      if (savedRecommendationSettings != true) {
        return null;
      }

      return profile;
    } on AuthException catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.message)));
      }
      return null;
    }
  }
}
