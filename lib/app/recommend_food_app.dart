import 'dart:async';

import 'package:flutter/material.dart';

import 'app_constants.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/mock_auth_repository.dart';
import '../repositories/mock_food_repository.dart';
import '../screens/food_recommendation_screen.dart';
import '../services/onboarding_progress_store.dart';

/// 앱 전체 테마와 첫 화면을 설정하는 루트 위젯입니다.
class RecommendFoodApp extends StatefulWidget {
  /// 음식 추천 앱의 루트 위젯을 만듭니다.
  const RecommendFoodApp({
    this.foodRepository = const MockFoodRepository(),
    this.authRepository = const MockAuthRepository(),
    this.userProfile = const UserProfile.guest(),
    this.onboardingProgressStore,
    this.showOnboarding = false,
    this.showGestureHint = false,
    this.showLikeTutorial = false,
    this.showRouletteTutorial = false,
    super.key,
  });

  /// 추천 음식 데이터를 제공할 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공할 저장소입니다.
  final AuthRepository authRepository;

  /// 첫 화면에 전달할 사용자 로그인 상태입니다.
  final UserProfile userProfile;

  /// 튜토리얼 완료 상태를 저장할 로컬 저장소
  final OnboardingProgressStore? onboardingProgressStore;

  /// 앱 시작 시 전체 온보딩 표시 여부
  final bool showOnboarding;

  /// 추천 카드 제스처 안내 표시 여부
  final bool showGestureHint;

  /// 좋아요 기능 안내 표시 여부
  final bool showLikeTutorial;

  /// 룰렛 기능 안내 표시 여부
  final bool showRouletteTutorial;

  @override
  State<RecommendFoodApp> createState() => _RecommendFoodAppState();
}

class _RecommendFoodAppState extends State<RecommendFoodApp> {
  late bool _showOnboarding;
  late bool _showGestureHint;
  late bool _showLikeTutorial;
  late bool _showRouletteTutorial;
  bool _showPostSignupTutorial = false;

  @override
  void initState() {
    super.initState();
    _showOnboarding = widget.showOnboarding;
    _showGestureHint = widget.showGestureHint;
    _showLikeTutorial = widget.showLikeTutorial;
    _showRouletteTutorial = widget.showRouletteTutorial;
  }

  void _completeLikeTutorial() {
    if (!_showLikeTutorial) {
      return;
    }
    setState(() {
      _showLikeTutorial = false;
    });
    final progressStore = widget.onboardingProgressStore;
    if (progressStore != null) {
      unawaited(progressStore.completeLikeTutorial());
    }
  }

  void _completeRouletteTutorial() {
    if (!_showRouletteTutorial) {
      return;
    }
    setState(() {
      _showRouletteTutorial = false;
    });
    final progressStore = widget.onboardingProgressStore;
    if (progressStore != null) {
      unawaited(progressStore.completeRouletteTutorial());
    }
  }

  Future<void> _startPostSignupTutorial() async {
    if (!mounted) {
      return;
    }
    setState(() {
      _showPostSignupTutorial = true;
    });
  }

  Future<void> _completePostSignupTutorial() async {
    await widget.onboardingProgressStore?.scheduleRouletteTutorial();
    if (!mounted) {
      return;
    }
    setState(() {
      _showRouletteTutorial = true;
      _showPostSignupTutorial = false;
    });
  }

  Future<void> _completeOnboarding() async {
    final progressStore = widget.onboardingProgressStore;
    await progressStore?.completeOnboarding();
    if (_showGestureHint) {
      await progressStore?.completeGestureHint();
    }
    if (!mounted) {
      return;
    }
    setState(() {
      _showOnboarding = false;
      _showGestureHint = false;
    });
  }

  void _completeGestureHint() {
    if (!_showGestureHint) {
      return;
    }
    setState(() {
      _showGestureHint = false;
    });
    final progressStore = widget.onboardingProgressStore;
    if (progressStore != null) {
      unawaited(progressStore.completeGestureHint());
    }
  }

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
        foodRepository: widget.foodRepository,
        authRepository: widget.authRepository,
        userProfile: widget.userProfile,
        showCoreTutorial: _showOnboarding,
        onCoreTutorialCompleted: _completeOnboarding,
        showGestureHint: !_showOnboarding && _showGestureHint,
        onGestureHintDismissed: _completeGestureHint,
        showLikeTutorial: _showLikeTutorial,
        onLikeTutorialCompleted: _completeLikeTutorial,
        showRouletteTutorial: _showRouletteTutorial,
        onRouletteTutorialCompleted: _completeRouletteTutorial,
        showPostSignupTutorial: _showPostSignupTutorial,
        onRegistrationCompleted: _startPostSignupTutorial,
        onPostSignupTutorialCompleted: _completePostSignupTutorial,
      ),
    );
  }
}
