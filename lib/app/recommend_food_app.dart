import 'package:flutter/material.dart';

import 'app_constants.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/mock_auth_repository.dart';
import '../repositories/mock_food_repository.dart';
import '../repositories/mock_settings_repository.dart';
import '../repositories/settings_repository.dart';
import '../screens/food_recommendation_screen.dart';

/// 앱 전체 테마와 첫 화면을 설정하는 루트 위젯입니다.
class RecommendFoodApp extends StatelessWidget {
  /// 음식 추천 앱의 루트 위젯을 만듭니다.
  const RecommendFoodApp({
    this.foodRepository = const MockFoodRepository(),
    this.settingsRepository = const MockSettingsRepository(),
    this.authRepository = const MockAuthRepository(),
    this.userProfile = const UserProfile.guest(),
    super.key,
  });

  /// 추천 음식 데이터를 제공할 저장소입니다.
  final FoodRepository foodRepository;

  /// 설정 화면 옵션을 제공할 저장소입니다.
  final SettingsRepository settingsRepository;

  /// 인증 기능을 제공할 저장소입니다.
  final AuthRepository authRepository;

  /// 첫 화면에 전달할 사용자 로그인 상태입니다.
  final UserProfile userProfile;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: AppStrings.title,
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(
          seedColor: AppColors.accent,
          brightness: Brightness.light,
        ),
        useMaterial3: true,
        scaffoldBackgroundColor: AppColors.background,
        fontFamilyFallback: const [
          'Apple SD Gothic Neo',
          'Noto Sans CJK KR',
          'Roboto',
        ],
      ),
      home: FoodRecommendationScreen(
        foodRepository: foodRepository,
        settingsRepository: settingsRepository,
        authRepository: authRepository,
        userProfile: userProfile,
      ),
    );
  }
}
