import 'dart:async';

import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../config/build_features.dart';
import '../models/auth_provider.dart';
import '../models/food_item.dart';
import '../models/recommendation_filter.dart';
import '../models/user_profile.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../services/auth_flow.dart';
import '../services/interstitial_ad_service.dart';
import '../widgets/food_hero_card.dart';
import '../widgets/login_prompt_sheet.dart';
import '../widgets/profile_menu_sheet.dart';
import '../widgets/recommendation_header.dart';
import 'bug_report_screen.dart';
import 'food_detail_screen.dart';
import 'food_search_screen.dart';
import 'liked_foods_screen.dart';
import 'settings_screen.dart';

/// 추천 음식 카드를 한 번에 하나씩 보여주는 메인 화면입니다.
class FoodRecommendationScreen extends StatefulWidget {
  /// 음식 추천 화면을 만듭니다.
  const FoodRecommendationScreen({
    required this.foodRepository,
    required this.authRepository,
    this.userProfile = const UserProfile.guest(),
    super.key,
  });

  /// 추천 음식 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 상단 인증 영역에 표시할 사용자 상태입니다.
  final UserProfile userProfile;

  @override
  State<FoodRecommendationScreen> createState() =>
      _FoodRecommendationScreenState();
}

class _FoodRecommendationScreenState extends State<FoodRecommendationScreen> {
  static const _maxRecommendationCount = 10;
  static const _resetLoadingDuration = Duration(milliseconds: 350);

  int _currentIndex = 0;
  int _recommendationResetCount = 0;
  bool _isLoadingRecommendations = false;
  bool _isResettingRecommendations = false;
  String? _recommendationLoadError;
  late UserProfile _userProfile;
  final InterstitialAdService _interstitialAdService = InterstitialAdService();
  List<FoodItem> _foods = const [];

  FoodItem get _food => _foods[_currentIndex];

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _interstitialAdService.load();
    _loadRecommendedFoods();
  }

  @override
  void dispose() {
    _interstitialAdService.dispose();
    super.dispose();
  }

  /// 저장소에서 추천 음식 목록을 받아오며 화면에는 최대 10개까지만 사용합니다.
  void _loadRecommendedFoods() {
    if (!_userProfile.isLoggedIn) {
      final result = widget.foodRepository.getRecommendedFoods();
      if (result is Future<List<FoodItem>>) {
        setState(() {
          _isLoadingRecommendations = true;
          _recommendationLoadError = null;
        });
        unawaited(_applyRecommendedFoods(result));
        return;
      }

      setState(() {
        _setRecommendedFoods(result);
        _isLoadingRecommendations = false;
      });
      return;
    }

    setState(() {
      _isLoadingRecommendations = true;
      _recommendationLoadError = null;
    });
    unawaited(_applyRecommendedFoods(_memberRecommendedFoods()));
  }

  Future<List<FoodItem>> _memberRecommendedFoods() async {
    final preferences = await widget.authRepository
        .getRecommendationPreferences();
    return Future.value(
      widget.foodRepository.getRecommendedFoods(
        filter: RecommendationFilter(
          cuisineTypes: preferences.cuisineTypeCodes,
          categories: preferences.categoryCodes,
        ),
      ),
    );
  }

  Future<void> _applyRecommendedFoods(
    Future<List<FoodItem>> foodsFuture,
  ) async {
    try {
      final foods = await foodsFuture;
      if (!mounted) {
        return;
      }
      setState(() {
        _setRecommendedFoods(foods);
        _isLoadingRecommendations = false;
      });
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _recommendationLoadError = error.toString();
        _isLoadingRecommendations = false;
      });
    }
  }

  void _setRecommendedFoods(List<FoodItem> foods) {
    _foods = foods.take(_maxRecommendationCount).toList();
    _currentIndex = 0;
    _recommendationLoadError = null;
  }

  /// 추천 목록을 다시 불러오는 동안 로딩 상태를 표시한 뒤 첫 번째 음식으로 돌아갑니다.
  Future<void> _resetRecommendations() async {
    if (_isResettingRecommendations) {
      return;
    }

    setState(() {
      _isResettingRecommendations = true;
    });

    await Future<void>.delayed(_resetLoadingDuration);

    if (!mounted) {
      return;
    }

    _recommendationResetCount += 1;
    if (_recommendationResetCount % 3 == 0) {
      await _interstitialAdService.showIfReady();
      if (!mounted) {
        return;
      }
    }

    _loadRecommendedFoods();
    if (!mounted) {
      return;
    }
    setState(() {
      _isResettingRecommendations = false;
    });
  }

  /// 왼쪽 스와이프 시 다음 음식으로 이동하고, 마지막 음식이면 추천 목록을 초기화합니다.
  void _showNextFood() {
    if (_isResettingRecommendations) {
      return;
    }
    if (_foods.isEmpty) {
      _loadRecommendedFoods();
      return;
    }

    if (_currentIndex == _foods.length - 1) {
      _resetRecommendations();
      return;
    }

    setState(() {
      _currentIndex += 1;
    });
  }

  /// 오른쪽 스와이프 시 이전 음식으로 이동하고, 첫 음식이면 추천 목록을 초기화합니다.
  void _showPreviousFood() {
    if (_isResettingRecommendations) {
      return;
    }
    if (_foods.isEmpty) {
      _loadRecommendedFoods();
      return;
    }

    if (_currentIndex == 0) {
      _resetRecommendations();
      return;
    }

    setState(() {
      _currentIndex -= 1;
    });
  }

  /// 현재 표시 중인 음식의 상세 화면을 엽니다.
  Future<void> _openDetail() async {
    if (_isResettingRecommendations || _foods.isEmpty) {
      return;
    }

    final profile = await Navigator.of(context).push<UserProfile?>(
      MaterialPageRoute<UserProfile?>(
        builder: (_) => FoodDetailScreen(
          food: _food,
          userProfile: _userProfile,
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
  }

  /// SSO 로그인 안내 모달을 엽니다.
  void _handleLoginPressed() {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (context) {
        return LoginPromptSheet(onProviderPressed: _handleAuthProviderPressed);
      },
    );
  }

  /// SSO 로그인 결과에 따라 기존 회원은 로그인 처리하고 신규 회원은 회원가입 화면을 엽니다.
  Future<void> _handleAuthProviderPressed(AuthProvider provider) async {
    Navigator.of(context).pop();

    final profile = await AuthFlow(
      authRepository: widget.authRepository,
      foodRepository: widget.foodRepository,
    ).signInWithProvider(context, provider);
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
  }

  /// 프로필 메뉴를 하단 시트로 표시합니다.
  void _openProfileMenu() {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (context) {
        return ProfileMenuSheet(
          userProfile: _userProfile,
          onLikedFoodsPressed: _openLikedFoodsScreen,
          onSettingsPressed: _openSettingsScreen,
          onBugReportPressed: _openBugReportScreen,
          onCrashlyticsTestPressed:
              (kDebugMode || BuildFeatures.crashlyticsTestEnabled)
              ? _showCrashlyticsTestDialog
              : null,
          onLogoutPressed: () {
            Navigator.of(context).pop();
            unawaited(widget.authRepository.signOut());
            setState(() {
              _userProfile = const UserProfile.guest();
            });
            _loadRecommendedFoods();
          },
        );
      },
    );
  }

  /// Debug 빌드에서 Crashlytics 수집 확인을 위한 강제 충돌을 실행합니다.
  Future<void> _showCrashlyticsTestDialog() async {
    Navigator.of(context).pop();
    final shouldCrash = await showDialog<bool>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text('Crashlytics 테스트'),
          content: const Text('테스트 충돌을 전송하기 위해 앱이 강제 종료됩니다. 계속하시겠습니까?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: const Text('취소'),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: const Text('강제 종료'),
            ),
          ],
        );
      },
    );
    if (shouldCrash == true) {
      FirebaseCrashlytics.instance.crash();
    }
  }

  /// 프로필 메뉴를 닫고 좋아요 한 음식 화면으로 이동합니다.
  void _openLikedFoodsScreen() {
    Navigator.of(context).pop();
    Navigator.of(context).push(
      createSlidePageRoute<void>(
        LikedFoodsScreen(foodRepository: widget.foodRepository),
      ),
    );
  }

  /// 프로필 메뉴를 닫고 버그 리포트 화면으로 이동합니다.
  void _openBugReportScreen() {
    Navigator.of(context).pop();
    Navigator.of(
      context,
    ).push(createSlidePageRoute<void>(const BugReportScreen()));
  }

  /// 프로필 메뉴를 닫고 설정 화면으로 이동합니다.
  Future<void> _openSettingsScreen() async {
    Navigator.of(context).pop();
    final result = await Navigator.of(context).push<Object?>(
      createSlidePageRoute<Object?>(
        SettingsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
        ),
      ),
    );
    if (!mounted) {
      return;
    }
    if (result == true) {
      setState(() {
        _userProfile = const UserProfile.guest();
      });
      return;
    }
    if (result is UserProfile) {
      setState(() {
        _userProfile = result;
      });
      _loadRecommendedFoods();
      return;
    }
    if (_userProfile.isLoggedIn) {
      _loadRecommendedFoods();
    }
  }

  Future<void> _openSearchScreen() async {
    final profile = await Navigator.of(context).push<UserProfile?>(
      createSlidePageRoute<UserProfile?>(
        FoodSearchScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
  }

  @override
  Widget build(BuildContext context) {
    final recommendationContent = _foods.isEmpty
        ? const SizedBox.shrink()
        : GestureDetector(
            onTap: _openDetail,
            onHorizontalDragEnd: (details) {
              final velocity = details.primaryVelocity ?? 0;
              if (velocity < -120) {
                _showNextFood();
              } else if (velocity > 120) {
                _showPreviousFood();
              }
            },
            child: AnimatedSwitcher(
              duration: const Duration(milliseconds: 260),
              transitionBuilder: (child, animation) {
                final offset = Tween<Offset>(
                  begin: const Offset(0.18, 0),
                  end: Offset.zero,
                ).animate(animation);
                return FadeTransition(
                  opacity: animation,
                  child: SlideTransition(position: offset, child: child),
                );
              },
              child: _isResettingRecommendations
                  ? const _RecommendationResetLoadingCard(
                      key: ValueKey('recommendationResetLoading'),
                    )
                  : FoodHeroCard(key: ValueKey(_food.name), food: _food),
            ),
          );

    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(25, 18, 25, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              RecommendationHeader(
                userProfile: _userProfile,
                onSearchPressed: _openSearchScreen,
                onLoginPressed: _handleLoginPressed,
                onProfilePressed: _openProfileMenu,
              ),
              const SizedBox(height: 18),
              Expanded(
                child: _RecommendationBody(
                  isLoading: _isLoadingRecommendations,
                  errorMessage: _recommendationLoadError,
                  hasFoods: _foods.isNotEmpty,
                  onRetry: _loadRecommendedFoods,
                  child: recommendationContent,
                ),
              ),
              const SizedBox(height: 16),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(
                  _foods.length,
                  (index) => AnimatedContainer(
                    duration: const Duration(milliseconds: 180),
                    width: index == _currentIndex ? 26 : 9,
                    height: 9,
                    margin: const EdgeInsets.symmetric(horizontal: 4),
                    decoration: BoxDecoration(
                      color: index == _currentIndex
                          ? AppColors.accent
                          : AppColors.indicatorInactive,
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _RecommendationBody extends StatelessWidget {
  const _RecommendationBody({
    required this.isLoading,
    required this.errorMessage,
    required this.hasFoods,
    required this.onRetry,
    required this.child,
  });

  final bool isLoading;
  final String? errorMessage;
  final bool hasFoods;
  final VoidCallback onRetry;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    if (isLoading && !hasFoods) {
      return const _RecommendationResetLoadingCard();
    }
    if (errorMessage != null && !hasFoods) {
      return _RecommendationErrorCard(message: errorMessage!, onRetry: onRetry);
    }
    if (!hasFoods) {
      return _RecommendationErrorCard(
        message: '추천 음식 정보가 없습니다.',
        onRetry: onRetry,
      );
    }
    return child;
  }
}

class _RecommendationErrorCard extends StatelessWidget {
  const _RecommendationErrorCard({
    required this.message,
    required this.onRetry,
  });

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: AppColors.border),
        borderRadius: BorderRadius.circular(28),
      ),
      child: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Text(
                '추천 음식을 불러올 수 없습니다',
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: AppColors.ink,
                  fontSize: 17,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 10),
              Text(
                message,
                textAlign: TextAlign.center,
                style: const TextStyle(
                  color: AppColors.muted,
                  fontSize: 13,
                  height: 1.4,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 18),
              FilledButton(onPressed: onRetry, child: const Text('다시 시도')),
            ],
          ),
        ),
      ),
    );
  }
}

class _RecommendationResetLoadingCard extends StatelessWidget {
  const _RecommendationResetLoadingCard({super.key});

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: AppColors.border),
        borderRadius: BorderRadius.circular(28),
      ),
      child: const Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            CircularProgressIndicator.adaptive(),
            SizedBox(height: 16),
            Text(
              '추천 리스트를 다시 불러오는 중',
              style: TextStyle(
                color: AppColors.ink,
                fontSize: 16,
                fontWeight: FontWeight.w900,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
