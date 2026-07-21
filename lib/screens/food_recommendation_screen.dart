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
import '../widgets/feature_coach_overlay.dart';
import '../widgets/login_prompt_sheet.dart';
import '../widgets/profile_menu_sheet.dart';
import '../widgets/recommendation_header.dart';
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
    this.showGestureHint = false,
    this.onGestureHintDismissed,
    this.showCoreTutorial = false,
    this.onCoreTutorialCompleted,
    this.showLikeTutorial = false,
    this.onLikeTutorialCompleted,
    this.showRouletteTutorial = false,
    this.onRouletteTutorialCompleted,
    this.onRegistrationCompleted,
    this.showPostSignupTutorial = false,
    this.onPostSignupTutorialCompleted,
    super.key,
  });

  /// 추천 음식 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 상단 인증 영역에 표시할 사용자 상태입니다.
  final UserProfile userProfile;

  final bool showGestureHint;

  final VoidCallback? onGestureHintDismissed;

  final bool showCoreTutorial;

  final Future<void> Function()? onCoreTutorialCompleted;

  final bool showLikeTutorial;

  final VoidCallback? onLikeTutorialCompleted;

  final bool showRouletteTutorial;

  final VoidCallback? onRouletteTutorialCompleted;

  final Future<void> Function()? onRegistrationCompleted;

  final bool showPostSignupTutorial;

  final Future<void> Function()? onPostSignupTutorialCompleted;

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
  late bool _showGestureHint;
  _CoreTutorialStep? _coreTutorialStep;
  final GlobalKey _recommendationCardKey = GlobalKey();
  Rect? _recommendationCardRect;
  bool _cardMeasurementScheduled = false;
  final GlobalKey _searchButtonKey = GlobalKey();
  Rect? _searchButtonRect;
  bool _searchButtonMeasurementScheduled = false;
  final GlobalKey _profileButtonKey = GlobalKey();
  Rect? _profileButtonRect;
  bool _profileButtonMeasurementScheduled = false;
  late bool _showPostSignupTutorial;
  late bool _showPostSignupProfileTutorial;
  String? _recommendationLoadError;
  late UserProfile _userProfile;
  final InterstitialAdService _interstitialAdService = InterstitialAdService();
  List<FoodItem> _foods = const [];

  FoodItem get _food => _foods[_currentIndex];

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _showGestureHint = widget.showGestureHint;
    _showPostSignupTutorial = widget.showPostSignupTutorial;
    _showPostSignupProfileTutorial = widget.showPostSignupTutorial;
    _coreTutorialStep = widget.showCoreTutorial
        ? _CoreTutorialStep.swipe
        : null;
    _interstitialAdService.load();
    _loadRecommendedFoods();
  }

  @override
  void didUpdateWidget(covariant FoodRecommendationScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.showPostSignupTutorial != widget.showPostSignupTutorial) {
      _showPostSignupTutorial = widget.showPostSignupTutorial;
      _showPostSignupProfileTutorial = widget.showPostSignupTutorial;
    }
  }

  void _skipRecommendationCoreTutorialStep() {
    switch (_coreTutorialStep) {
      case _CoreTutorialStep.swipe:
        setState(() {
          _coreTutorialStep = _CoreTutorialStep.cardTap;
        });
      case _CoreTutorialStep.cardTap:
        setState(() {
          _coreTutorialStep = _CoreTutorialStep.detailTab;
        });
        unawaited(_openDetail());
      case _CoreTutorialStep.search:
        unawaited(_showMemberFeatureIntroduction());
      case _CoreTutorialStep.detailTab:
      case null:
        return;
    }
  }

  void _completeLikeTutorial() {
    widget.onLikeTutorialCompleted?.call();
  }

  void _completeRouletteTutorial() {
    widget.onRouletteTutorialCompleted?.call();
  }

  void _dismissGestureHint() {
    if (!_showGestureHint) {
      return;
    }
    setState(() {
      _showGestureHint = false;
    });
    widget.onGestureHintDismissed?.call();
  }

  void _scheduleRecommendationCardMeasurement() {
    if (_cardMeasurementScheduled) {
      return;
    }
    _cardMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _cardMeasurementScheduled = false;
      final renderObject = _recommendationCardKey.currentContext
          ?.findRenderObject();
      if (!mounted || renderObject is! RenderBox || !renderObject.hasSize) {
        return;
      }
      final overlayRenderObject = context.findRenderObject();
      if (overlayRenderObject is! RenderBox) {
        return;
      }
      final nextRect =
          renderObject.localToGlobal(
            Offset.zero,
            ancestor: overlayRenderObject,
          ) &
          renderObject.size;
      if (_recommendationCardRect == nextRect) {
        return;
      }
      setState(() {
        _recommendationCardRect = nextRect;
      });
    });
  }

  void _scheduleSearchButtonMeasurement() {
    if (_searchButtonMeasurementScheduled) {
      return;
    }
    _searchButtonMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _searchButtonMeasurementScheduled = false;
      final renderObject = _searchButtonKey.currentContext?.findRenderObject();
      if (!mounted || renderObject is! RenderBox || !renderObject.hasSize) {
        return;
      }
      final overlayRenderObject = context.findRenderObject();
      if (overlayRenderObject is! RenderBox) {
        return;
      }
      final nextRect =
          renderObject.localToGlobal(
            Offset.zero,
            ancestor: overlayRenderObject,
          ) &
          renderObject.size;
      if (_searchButtonRect == nextRect) {
        return;
      }
      setState(() {
        _searchButtonRect = nextRect;
      });
    });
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
          showCoreTabTutorial: _coreTutorialStep == _CoreTutorialStep.detailTab,
          onCoreTabTutorialCompleted: () {
            if (!mounted) {
              return;
            }
            setState(() {
              _coreTutorialStep = _CoreTutorialStep.search;
            });
          },
          showLikeTutorial: widget.showLikeTutorial,
          onLikeTutorialCompleted: _completeLikeTutorial,
          onRegistrationCompleted: widget.onRegistrationCompleted,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
  }

  void _handleRecommendationTap() {
    if (_coreTutorialStep == _CoreTutorialStep.swipe) {
      return;
    }
    if (_coreTutorialStep == _CoreTutorialStep.cardTap) {
      setState(() {
        _coreTutorialStep = _CoreTutorialStep.detailTab;
      });
    }
    unawaited(_openDetail());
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

    final profile =
        await AuthFlow(
          authRepository: widget.authRepository,
          foodRepository: widget.foodRepository,
        ).signInWithProvider(
          context,
          provider,
          onRegistrationCompleted: widget.onRegistrationCompleted,
        );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
  }

  /// 프로필 메뉴를 새 화면으로 표시합니다.
  void _openProfileMenu() {
    final showSettingsTutorial = _showPostSignupTutorial;
    if (_showPostSignupProfileTutorial) {
      setState(() {
        _showPostSignupProfileTutorial = false;
      });
    }

    unawaited(
      Navigator.of(context).push<void>(
        createSlidePageRoute<void>(
          ProfileMenuSheet(
            userProfile: _userProfile,
            onLikedFoodsPressed: _openLikedFoodsScreen,
            onSettingsPressed: _openSettingsScreen,
            showSettingsTutorial: showSettingsTutorial,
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
          ),
        ),
      ),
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
  Future<void> _openLikedFoodsScreen() async {
    Navigator.of(context).pop();
    final profile = await Navigator.of(context).push<UserProfile?>(
      createSlidePageRoute<UserProfile?>(
        LikedFoodsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
          showRouletteTutorial: widget.showRouletteTutorial,
          onRouletteTutorialCompleted: _completeRouletteTutorial,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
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
          showRecommendationSettingsTutorial: _showPostSignupTutorial,
          onRecommendationSettingsSaved: widget.onPostSignupTutorialCompleted,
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
    final shouldShowMemberFeatureIntroduction =
        _coreTutorialStep == _CoreTutorialStep.search;
    final profile = await Navigator.of(context).push<UserProfile?>(
      createSlidePageRoute<UserProfile?>(
        FoodSearchScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
        ),
      ),
    );
    if (!mounted) {
      return;
    }
    if (profile != null) {
      setState(() {
        _userProfile = profile;
      });
      _loadRecommendedFoods();
    }
    if (shouldShowMemberFeatureIntroduction) {
      await _showMemberFeatureIntroduction();
    }
  }

  /// 핵심 튜토리얼의 마지막 단계로 회원 기능을 소개합니다.
  Future<void> _showMemberFeatureIntroduction() async {
    setState(() {
      _coreTutorialStep = null;
    });
    await showModalBottomSheet<void>(
      context: context,
      isDismissible: false,
      enableDrag: false,
      showDragHandle: true,
      builder: (sheetContext) {
        return _MemberFeatureIntroductionSheet(
          isLoggedIn: _userProfile.isLoggedIn,
          onConfirmPressed: () => Navigator.of(sheetContext).pop(),
          onLoginPressed: () {
            Navigator.of(sheetContext).pop();
            _handleLoginPressed();
          },
        );
      },
    );
    if (!mounted) {
      return;
    }
    await widget.onCoreTutorialCompleted?.call();
  }

  void _handleSearchPressed() {
    if (_coreTutorialStep != null &&
        _coreTutorialStep != _CoreTutorialStep.search) {
      return;
    }
    unawaited(_openSearchScreen());
  }

  @override
  Widget build(BuildContext context) {
    if (_coreTutorialStep == _CoreTutorialStep.swipe ||
        _coreTutorialStep == _CoreTutorialStep.cardTap) {
      _scheduleRecommendationCardMeasurement();
    } else if (_coreTutorialStep == _CoreTutorialStep.search) {
      _scheduleSearchButtonMeasurement();
    }
    if (_showPostSignupProfileTutorial && _userProfile.isLoggedIn) {
      _scheduleProfileButtonMeasurement();
    }

    final recommendationContent = _foods.isEmpty
        ? const SizedBox.shrink()
        : Stack(
            fit: StackFit.expand,
            children: [
              GestureDetector(
                onTap: _handleRecommendationTap,
                onHorizontalDragEnd: (details) {
                  final velocity = details.primaryVelocity ?? 0;
                  if (velocity.abs() > 120) {
                    _dismissGestureHint();
                    if (_coreTutorialStep == _CoreTutorialStep.swipe) {
                      setState(() {
                        _coreTutorialStep = _CoreTutorialStep.cardTap;
                      });
                    }
                  }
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
              ),
              if (_showGestureHint)
                const Positioned(
                  top: 24,
                  left: 20,
                  right: 20,
                  child: _RecommendationGestureHint(),
                ),
            ],
          );

    return FeatureCoachOverlay(
      isVisible: _showPostSignupProfileTutorial && _userProfile.isLoggedIn,
      spotlightPadding: 4,
      spotlightBuilder: (size) =>
          _profileButtonRect ?? Rect.fromLTWH(size.width - 73, 24, 48, 48),
      message: '프로필 아이콘을 눌러주세요',
      instruction: '추천 음식 리스트를 설정하러 갈게요.',
      onSkip: _openProfileMenu,
      child: FeatureCoachOverlay(
        isVisible: _coreTutorialStep != null,
        spotlightPadding:
            _coreTutorialStep == _CoreTutorialStep.swipe ||
                _coreTutorialStep == _CoreTutorialStep.cardTap
            ? 0
            : 4,
        spotlightBuilder: (size) {
          if (_coreTutorialStep == _CoreTutorialStep.search) {
            return _searchButtonRect ??
                Rect.fromLTWH(size.width - 132, 72, 48, 48);
          }
          return _recommendationCardRect ??
              Rect.fromLTWH(25, 145, size.width - 50, size.height - 235);
        },
        message: switch (_coreTutorialStep) {
          _CoreTutorialStep.swipe => '카드를 좌우로 밀어보세요',
          _CoreTutorialStep.cardTap => '추천 카드를 눌러보세요',
          _CoreTutorialStep.search => '검색 버튼을 눌러 원하는 음식을 찾아보세요',
          _ => '',
        },
        instruction: switch (_coreTutorialStep) {
          _CoreTutorialStep.swipe => '실제로 스와이프하면 다음 안내로 넘어갑니다.',
          _CoreTutorialStep.cardTap => '음식 정보와 레시피를 확인할 수 있어요.',
          _CoreTutorialStep.search => '오른쪽 위 검색 아이콘을 눌러주세요.',
          _ => null,
        },
        onSkip: _skipRecommendationCoreTutorialStep,
        child: Scaffold(
          body: SafeArea(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(25, 18, 25, 20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  RecommendationHeader(
                    userProfile: _userProfile,
                    onSearchPressed: _handleSearchPressed,
                    onLoginPressed: _handleLoginPressed,
                    onProfilePressed: _openProfileMenu,
                    searchButtonKey: _searchButtonKey,
                    profileButtonKey: _profileButtonKey,
                  ),
                  const SizedBox(height: 18),
                  Expanded(
                    child: KeyedSubtree(
                      key: _recommendationCardKey,
                      child: _RecommendationBody(
                        isLoading: _isLoadingRecommendations,
                        errorMessage: _recommendationLoadError,
                        hasFoods: _foods.isNotEmpty,
                        onRetry: _loadRecommendedFoods,
                        child: recommendationContent,
                      ),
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
        ),
      ),
    );
  }

  void _scheduleProfileButtonMeasurement() {
    if (_profileButtonMeasurementScheduled) {
      return;
    }
    _profileButtonMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _profileButtonMeasurementScheduled = false;
      final renderObject = _profileButtonKey.currentContext?.findRenderObject();
      final overlayRenderObject = context.findRenderObject();
      if (!mounted ||
          renderObject is! RenderBox ||
          overlayRenderObject is! RenderBox ||
          !renderObject.hasSize) {
        return;
      }
      final nextRect =
          renderObject.localToGlobal(
            Offset.zero,
            ancestor: overlayRenderObject,
          ) &
          renderObject.size;
      if (_profileButtonRect != nextRect) {
        setState(() => _profileButtonRect = nextRect);
      }
    });
  }
}

enum _CoreTutorialStep { swipe, cardTap, detailTab, search }

class _MemberFeatureIntroductionSheet extends StatelessWidget {
  const _MemberFeatureIntroductionSheet({
    required this.isLoggedIn,
    required this.onConfirmPressed,
    required this.onLoginPressed,
  });

  final bool isLoggedIn;
  final VoidCallback onConfirmPressed;
  final VoidCallback onLoginPressed;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      top: false,
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(24, 8, 24, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Icon(Icons.casino_rounded, size: 54, color: AppColors.accent),
            const SizedBox(height: 12),
            Text(
              isLoggedIn ? '좋아요 음식으로 룰렛을 돌려보세요' : '로그인하면 이런 기능을 쓸 수 있어요',
              textAlign: TextAlign.center,
              style: const TextStyle(
                color: AppColors.ink,
                fontSize: 22,
                fontWeight: FontWeight.w900,
              ),
            ),
            const SizedBox(height: 18),
            Container(
              padding: const EdgeInsets.all(18),
              decoration: BoxDecoration(
                color: AppColors.accent.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(18),
              ),
              child: const Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(Icons.favorite_rounded, color: AppColors.accent),
                  SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '좋아요 음식 룰렛',
                          style: TextStyle(
                            color: AppColors.ink,
                            fontSize: 17,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                        SizedBox(height: 5),
                        Text(
                          '좋아요 한 음식들을 후보로 룰렛을 돌려 오늘 먹을 메뉴를 골라보세요.',
                          style: TextStyle(
                            color: AppColors.muted,
                            height: 1.45,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 20),
            FilledButton(
              key: const ValueKey('memberFeatureIntroductionAction'),
              onPressed: isLoggedIn ? onConfirmPressed : onLoginPressed,
              style: FilledButton.styleFrom(
                minimumSize: const Size.fromHeight(52),
              ),
              child: Text(isLoggedIn ? '확인' : '로그인 / 회원가입'),
            ),
            if (!isLoggedIn) ...[
              const SizedBox(height: 8),
              TextButton(
                onPressed: onConfirmPressed,
                child: const Text('나중에 할게요'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _RecommendationGestureHint extends StatelessWidget {
  const _RecommendationGestureHint();

  @override
  Widget build(BuildContext context) {
    return IgnorePointer(
      child: TweenAnimationBuilder<double>(
        tween: Tween(begin: -10, end: 10),
        duration: const Duration(milliseconds: 700),
        curve: Curves.easeInOut,
        builder: (context, offset, child) {
          return Transform.translate(offset: Offset(offset, 0), child: child);
        },
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: const Color(0xE6211F1B),
            borderRadius: BorderRadius.circular(999),
            boxShadow: const [
              BoxShadow(
                color: Color(0x33000000),
                blurRadius: 14,
                offset: Offset(0, 6),
              ),
            ],
          ),
          child: const Padding(
            padding: EdgeInsets.symmetric(horizontal: 18, vertical: 12),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Icon(Icons.swipe_rounded, color: Colors.white, size: 23),
                SizedBox(width: 9),
                Flexible(
                  child: Text(
                    '좌우로 밀어 다른 메뉴 보기',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
              ],
            ),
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
