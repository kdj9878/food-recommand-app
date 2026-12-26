import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

import 'dart:async';

import 'package:firebase_crashlytics/firebase_crashlytics.dart';
import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../config/build_features.dart';
import '../controllers/recommendation_core_tutorial_config.dart';
import '../controllers/recommendation_core_tutorial_controller.dart';
import '../controllers/food_recommendation_controller.dart';
import '../models/auth_provider.dart';
import '../models/food_item.dart';
import '../models/user_profile.dart';
import '../navigation/settings_result.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/release_notes_repository.dart';
import '../services/auth_flow.dart';
import '../services/crash_diagnostics_test_action.dart';
import '../services/food_image_preloader.dart';
import '../services/interstitial_ad_service.dart';
import '../services/personal_data_processing_consent_service.dart';
import '../widgets/food_hero_card.dart';
import '../widgets/horizontal_swipe_pager.dart';
import '../widgets/feature_coach_overlay.dart';
import '../widgets/login_prompt_sheet.dart';
import '../widgets/recommendation_header.dart';
import 'food_detail_screen.dart';
import 'food_search_screen.dart';
import 'liked_foods_screen.dart';
import 'profile_menu_screen.dart';
import 'settings_screen.dart';
import 'release_notes_screen.dart';

/// 추천 음식 카드를 한 번에 하나씩 보여주는 메인 화면.
class FoodRecommendationScreen extends StatefulWidget {
  /// 음식 추천 화면을 생성
  const FoodRecommendationScreen({
    required this.foodRepository,
    required this.authRepository,
    this.releaseNotesRepository = const ApiReleaseNotesRepository(),
    this.userProfile = const UserProfile.guest(),
    this.showGestureHint = false,
    this.onGestureHintDismissed,
    this.showCoreTutorial = false,
    this.onCoreTutorialCompleted,
    this.showLikeTutorial = false,
    this.onLikeTutorialCompleted,
    this.showRouletteTutorial = false,
    this.onRouletteTutorialCompleted,
    this.showLikedFoodsButtonTutorial = false,
    this.onLikedFoodsButtonTutorialCompleted,
    this.onRegistrationCompleted,
    this.showPostSignupTutorial = false,
    this.onPostSignupTutorialCompleted,
    super.key,
  });

  /// 추천 음식 데이터를 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 메뉴에서 공개 업데이트 내역을 조회하는 저장소
  final ReleaseNotesRepository releaseNotesRepository;

  /// 상단 인증 영역에 표시할 사용자 상태.
  final UserProfile userProfile;

  /// 추천 카드 제스처 안내 표시 여부
  final bool showGestureHint;

  /// 추천 카드 제스처 안내 종료 콜백
  final VoidCallback? onGestureHintDismissed;

  /// 핵심 추천 기능 튜토리얼 표시 여부
  final bool showCoreTutorial;

  /// 핵심 추천 기능 튜토리얼 완료 콜백
  final Future<void> Function()? onCoreTutorialCompleted;

  /// 좋아요 기능 안내 표시 여부
  final bool showLikeTutorial;

  /// 좋아요 기능 안내 완료 콜백
  final VoidCallback? onLikeTutorialCompleted;

  /// 룰렛 기능 안내 표시 여부
  final bool showRouletteTutorial;

  /// 룰렛 기능 안내 완료 콜백
  final VoidCallback? onRouletteTutorialCompleted;

  /// 좋아요 음식 버튼 안내 표시 여부
  final bool showLikedFoodsButtonTutorial;

  /// 좋아요 음식 버튼 안내 완료 콜백
  final Future<void> Function()? onLikedFoodsButtonTutorialCompleted;

  /// 추천 화면에서 회원가입을 마친 뒤 실행할 콜백
  final Future<void> Function()? onRegistrationCompleted;

  /// 회원가입 직후 기능 안내 표시 여부
  final bool showPostSignupTutorial;

  /// 회원가입 직후 기능 안내 완료 콜백
  final Future<void> Function()? onPostSignupTutorialCompleted;

  @override
  State<FoodRecommendationScreen> createState() =>
      _FoodRecommendationScreenState();
}

class _FoodRecommendationScreenState extends State<FoodRecommendationScreen>
    with LanguageAwareState<FoodRecommendationScreen> {
  static const _resetLoadingDuration = Duration(milliseconds: 350);

  int _recommendationResetCount = 0;
  bool _isResettingRecommendations = false;
  late bool _showGestureHint;
  late final RecommendationCoreTutorialController _coreTutorialController;
  Rect? _recommendationCardRect;
  Rect? _searchButtonRect;
  Rect? _likedFoodsButtonRect;
  Rect? _profileButtonRect;
  late bool _showPostSignupTutorial;
  late bool _showPostSignupProfileTutorial;
  late bool _showLikedFoodsButtonTutorial;
  late UserProfile _userProfile;
  late final FoodRecommendationController _recommendationController;
  late final FoodImagePreloader _imagePreloader;
  final InterstitialAdService _interstitialAdService = InterstitialAdService();

  FoodItem get _food => _recommendationController.currentFood;

  @override
  void onLanguageChanged() {
    _recommendationController.invalidateLanguage();
    _loadRecommendedFoods();
  }

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _showGestureHint = widget.showGestureHint;
    _showPostSignupTutorial = widget.showPostSignupTutorial;
    _showPostSignupProfileTutorial = widget.showPostSignupTutorial;
    _showLikedFoodsButtonTutorial = widget.showLikedFoodsButtonTutorial;
    _coreTutorialController = RecommendationCoreTutorialController(
      isEnabled: widget.showCoreTutorial,
    );
    _recommendationController = FoodRecommendationController(
      foodRepository: widget.foodRepository,
      authRepository: widget.authRepository,
    )..addListener(_handleRecommendationChanged);
    _interstitialAdService.load();
    _imagePreloader = FoodImagePreloader(
      loadImage: (url) => precacheImage(
        NetworkImage(url),
        context,
        onError: (_, _) {
          // 실패한 사전 요청으로 추천 화면 전체의 오류를 보고하지 않음
        },
      ),
    );
    _loadRecommendedFoods();
  }

  @override
  void didUpdateWidget(covariant FoodRecommendationScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.showPostSignupTutorial != widget.showPostSignupTutorial) {
      _showPostSignupTutorial = widget.showPostSignupTutorial;
      _showPostSignupProfileTutorial = widget.showPostSignupTutorial;
    }
    if (oldWidget.showLikedFoodsButtonTutorial !=
        widget.showLikedFoodsButtonTutorial) {
      _showLikedFoodsButtonTutorial = widget.showLikedFoodsButtonTutorial;
    }
  }

  void _skipRecommendationCoreTutorialStep() {
    _advanceCoreTutorial(RecommendationCoreTutorialEvent.skip);
  }

  void _advanceCoreTutorial(RecommendationCoreTutorialEvent event) {
    final previousStep = _coreTutorialController.step;
    final effect = _coreTutorialController.advance(event);
    if (mounted && previousStep != _coreTutorialController.step) {
      setState(() {});
    }
    switch (effect) {
      case RecommendationCoreTutorialEffect.none:
        return;
      case RecommendationCoreTutorialEffect.openDetail:
        unawaited(_openDetail());
      case RecommendationCoreTutorialEffect.showMemberFeatures:
        unawaited(_showMemberFeatureIntroduction());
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

  @override
  void dispose() {
    _imagePreloader.dispose();
    _recommendationController
      ..removeListener(_handleRecommendationChanged)
      ..dispose();
    _interstitialAdService.dispose();
    super.dispose();
  }

  void _handleRecommendationChanged() {
    if (mounted) {
      setState(() {});
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        _imagePreloader.update(
          urls: _recommendationController.isLoading
              ? const []
              : _recommendationController.foods
                    .map((food) => food.imageUrl)
                    .toList(growable: false),
          currentIndex: _recommendationController.currentIndex,
        );
      });
    }
  }

  /// 저장소에서 추천 음식 목록을 받아오며 화면에는 최대 10개까지만 사용.
  void _loadRecommendedFoods() {
    unawaited(
      _recommendationController.load(isLoggedIn: _userProfile.isLoggedIn),
    );
  }

  /// 추천 목록을 다시 불러오는 동안 로딩 상태를 표시한 뒤 첫 번째 음식으로 복귀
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

  /// 왼쪽 스와이프 시 다음 음식으로 이동하고, 마지막 음식이면 추천 목록을 초기화.
  void _showNextFood() {
    if (_isResettingRecommendations) {
      return;
    }
    if (!_recommendationController.hasFoods) {
      _loadRecommendedFoods();
      return;
    }

    if (!_recommendationController.moveNext()) {
      _resetRecommendations();
    }
  }

  /// 오른쪽 스와이프 시 이전 음식으로 이동하고, 첫 음식이면 추천 목록을 초기화.
  void _showPreviousFood() {
    if (_isResettingRecommendations) {
      return;
    }
    if (!_recommendationController.hasFoods) {
      _loadRecommendedFoods();
      return;
    }

    if (!_recommendationController.movePrevious()) {
      _resetRecommendations();
    }
  }

  /// 음식 전환 완료 시 제스처 안내를 닫고 스와이프 튜토리얼을 다음 단계로 이동
  void _handleSwipeCompleted({required bool next}) {
    _dismissGestureHint();
    if (_coreTutorialController.step == RecommendationCoreTutorialStep.swipe) {
      _advanceCoreTutorial(RecommendationCoreTutorialEvent.cardSwiped);
    }
    if (next) {
      _showNextFood();
    } else {
      _showPreviousFood();
    }
  }

  /// 현재 표시 중인 음식의 상세 화면을 열기
  Future<void> _openDetail() async {
    if (_isResettingRecommendations || !_recommendationController.hasFoods) {
      return;
    }
    unawaited(
      _recommendationController
          .recordCurrentRecommendationSelection()
          .catchError((_) {}),
    );

    final profile = await Navigator.of(context).push<UserProfile?>(
      MaterialPageRoute<UserProfile?>(
        builder: (_) => FoodDetailScreen(
          food: _food,
          userProfile: _userProfile,
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          showCoreTabTutorial:
              _coreTutorialController.step ==
              RecommendationCoreTutorialStep.detailTab,
          onCoreTabTutorialCompleted: () {
            if (!mounted) {
              return;
            }
            _advanceCoreTutorial(
              RecommendationCoreTutorialEvent.detailTabCompleted,
            );
          },
          showLikeTutorial: widget.showLikeTutorial,
          onLikeTutorialCompleted: _completeLikeTutorial,
          onRegistrationCompleted: widget.onRegistrationCompleted,
          onUserProfileChanged: (profile) {
            if (!mounted) return;
            setState(() => _userProfile = profile);
          },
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
    if (_coreTutorialController.step == RecommendationCoreTutorialStep.swipe) {
      return;
    }
    if (_coreTutorialController.step ==
        RecommendationCoreTutorialStep.cardTap) {
      _advanceCoreTutorial(RecommendationCoreTutorialEvent.cardTapped);
      return;
    }
    unawaited(_openDetail());
  }

  /// SSO 로그인 안내 모달을 열기
  Future<void> _handleLoginPressed() async {
    final profile = await showModalBottomSheet<UserProfile>(
      context: context,
      showDragHandle: true,
      builder: (sheetContext) {
        return LoginPromptSheet(
          consentRepository: widget.authRepository,
          onProviderPressed: (provider) =>
              _handleAuthProviderPressed(sheetContext, provider),
        );
      },
    );
    // 로그인 또는 회원가입 후 프로필이 null이면 로그인 실패로 간주하고 아무 작업도 하지 않음
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
  }

  /// SSO 로그인 결과에 따라 기존 회원은 로그인 처리하고 신규 회원은 회원가입 화면을 열기
  Future<UserProfile?> _handleAuthProviderPressed(
    BuildContext sheetContext,
    AuthProvider provider,
  ) async {
    var dismissedForRegistration = false;
    final profile =
        await AuthFlow(
          authRepository: widget.authRepository,
          foodRepository: widget.foodRepository,
        ).signInWithProvider(
          context,
          provider,
          onRegistrationRequired: () async {
            if (sheetContext.mounted) {
              final sheetRoute = ModalRoute.of(sheetContext);
              dismissedForRegistration = true;
              Navigator.of(sheetContext).pop();
              await sheetRoute?.completed;
            }
          },
          onRegistrationCompleted: widget.onRegistrationCompleted,
        );
    // 로그인 또는 회원가입 후 프로필이 null이면 로그인 실패로 간주하고 아무 작업도 하지 않음
    if (!mounted || profile == null || !dismissedForRegistration) {
      return profile;
    }
    setState(() {
      _userProfile = profile;
    });
    _loadRecommendedFoods();
    return null;
  }

  /// 로그인 여부에 맞는 공통 메뉴를 새 화면으로 표시
  void _openProfileMenu() {
    final showSettingsTutorial = _showPostSignupTutorial;
    if (_showPostSignupProfileTutorial) {
      setState(() {
        _showPostSignupProfileTutorial = false;
      });
    }

    final route = createSlidePageRoute<void>(
      ProfileMenuScreen(
        userProfile: _userProfile,
        onSettingsPressed: _openSettingsScreen,
        onReleaseNotesPressed: () {
          Navigator.of(context).push<void>(
            createSlidePageRoute<void>(
              ReleaseNotesScreen(repository: widget.releaseNotesRepository),
            ),
          );
        },
        showSettingsTutorial: showSettingsTutorial,
        onCrashlyticsTestPressed: BuildFeatures.showCrashTestMenu()
            ? _showCrashlyticsTestDialog
            : null,
        onLogoutPressed: () async {
          Navigator.of(context).pop();
          await widget.authRepository.signOut();
          await PersonalDataProcessingConsentService.instance.reset();
          if (!mounted) {
            return;
          }
          setState(() {
            _userProfile = const UserProfile.guest();
          });
          _loadRecommendedFoods();
        },
      ),
    );
    unawaited(Navigator.of(context).push<void>(route));
  }

  /// 개발·내부 테스트 빌드에서 사용자 확인 후 테스트 충돌 실행
  Future<void> _showCrashlyticsTestDialog() async {
    Navigator.of(context).pop();
    final shouldCrash = await showDialog<bool>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: Text(appL10n.crashTest),
          content: Text(appL10n.crashTestConfirmation),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: Text(appL10n.cancel),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: Text(appL10n.forceQuit),
            ),
          ],
        );
      },
    );
    if (shouldCrash == true) {
      final crashlytics = FirebaseCrashlytics.instance;
      await CrashDiagnosticsTestAction(
        setCustomKey: (key, value) => crashlytics.setCustomKey(key, value),
        crash: () async {
          crashlytics.crash();
        },
      ).run(internalTest: BuildFeatures.internalCrashTestEnabled);
    }
  }

  /// 좋아요 한 음식 화면으로 이동.
  Future<void> _openLikedFoodsScreen() async {
    final continueToRouletteTutorial = _showLikedFoodsButtonTutorial;
    if (continueToRouletteTutorial) {
      setState(() {
        _showLikedFoodsButtonTutorial = false;
      });
      await widget.onLikedFoodsButtonTutorialCompleted?.call();
      if (!mounted) {
        return;
      }
    }
    final profile = await Navigator.of(context).push<UserProfile?>(
      createSlidePageRoute<UserProfile?>(
        LikedFoodsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
          showRouletteTutorial:
              widget.showRouletteTutorial || continueToRouletteTutorial,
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

  /// 화면 이동 없이 좋아요 음식 버튼 안내를 완료.
  void _skipLikedFoodsButtonTutorial() {
    if (!_showLikedFoodsButtonTutorial) {
      return;
    }
    setState(() {
      _showLikedFoodsButtonTutorial = false;
    });
    unawaited(widget.onLikedFoodsButtonTutorialCompleted?.call());
  }

  /// 메뉴 위에 설정을 표시하고 탈퇴·가입 안내 완료 시 메뉴까지 닫기
  Future<void> _openSettingsScreen() async {
    var tutorialCompleted = false;
    final result = await Navigator.of(context).push<SettingsResult>(
      createSlidePageRoute<SettingsResult>(
        SettingsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
          showRecommendationSettingsTutorial: _showPostSignupTutorial,
          onRecommendationSettingsSaved: () async {
            await widget.onPostSignupTutorialCompleted?.call();
            tutorialCompleted = true;
          },
          onHistoryUsageConsentChanged: (_) async {
            _loadRecommendedFoods();
          },
        ),
      ),
    );
    if (!mounted) {
      return;
    }
    // 탈퇴 후 계정 메뉴 노출 방지 및 가입 안내의 다음 단계로 복귀
    if (result is SettingsAccountDeleted || tutorialCompleted) {
      Navigator.of(context).pop();
    }
    switch (result) {
      case SettingsAccountDeleted():
        setState(() {
          _userProfile = const UserProfile.guest();
        });
      case SettingsProfileUpdated(:final profile):
        setState(() {
          _userProfile = profile;
        });
        _loadRecommendedFoods();
      case null:
        if (_userProfile.isLoggedIn) {
          _loadRecommendedFoods();
        }
    }
  }

  Future<void> _openSearchScreen() async {
    final shouldShowMemberFeatureIntroduction =
        _coreTutorialController.step == RecommendationCoreTutorialStep.search;
    final profile = await Navigator.of(context).push<UserProfile?>(
      createSlidePageRoute<UserProfile?>(
        FoodSearchScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: _userProfile,
          onUserProfileChanged: (profile) {
            if (!mounted) return;
            setState(() => _userProfile = profile);
            _loadRecommendedFoods();
          },
          historyUsageConsented:
              _recommendationController.historyUsageConsented,
        ),
      ),
    );
    if (!mounted) {
      return;
    }
    if (profile != null && !identical(_userProfile, profile)) {
      setState(() {
        _userProfile = profile;
      });
      _loadRecommendedFoods();
    }
    if (shouldShowMemberFeatureIntroduction) {
      _advanceCoreTutorial(RecommendationCoreTutorialEvent.searchReturned);
    }
  }

  /// 핵심 튜토리얼의 마지막 단계로 회원 기능을 소개.
  Future<void> _showMemberFeatureIntroduction() async {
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
    if (_coreTutorialController.step != null &&
        _coreTutorialController.step != RecommendationCoreTutorialStep.search) {
      return;
    }
    unawaited(_openSearchScreen());
  }

  @override
  Widget build(BuildContext context) {
    final foods = _recommendationController.foods;
    final currentIndex = _recommendationController.currentIndex;
    final coreTutorialStep = _coreTutorialController.step;
    final coreTutorialConfig = coreTutorialStep == null
        ? null
        : recommendationCoreTutorialConfigs[coreTutorialStep];
    final recommendationContent = !_recommendationController.hasFoods
        ? const SizedBox.shrink()
        : Stack(
            fit: StackFit.expand,
            children: [
              if (_isResettingRecommendations)
                const _RecommendationResetLoadingCard(
                  key: ValueKey('recommendationResetLoading'),
                )
              else
                HorizontalSwipePager(
                  key: ObjectKey(_recommendationController.foods),
                  current: CoachSpotlightTarget(
                    onRectChanged: (rect) {
                      if (mounted && _recommendationCardRect != rect) {
                        setState(() => _recommendationCardRect = rect);
                      }
                    },
                    child: FoodHeroCard(food: _food),
                  ),
                  previous: currentIndex > 0
                      ? FoodHeroCard(food: foods[currentIndex - 1])
                      : const _RecommendationRefreshCard(),
                  next: currentIndex < foods.length - 1
                      ? FoodHeroCard(food: foods[currentIndex + 1])
                      : const _RecommendationRefreshCard(),
                  beforePrevious: currentIndex > 1
                      ? FoodHeroCard(food: foods[currentIndex - 2])
                      : currentIndex == 1
                      ? const _RecommendationRefreshCard()
                      : null,
                  afterNext: currentIndex < foods.length - 2
                      ? FoodHeroCard(food: foods[currentIndex + 2])
                      : currentIndex == foods.length - 2
                      ? const _RecommendationRefreshCard()
                      : null,
                  onTap: _handleRecommendationTap,
                  onNext: () => _handleSwipeCompleted(next: true),
                  onPrevious: () => _handleSwipeCompleted(next: false),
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
      isVisible: _showLikedFoodsButtonTutorial && _userProfile.isLoggedIn,
      spotlightPadding: 4,
      spotlightBuilder: (size) =>
          _likedFoodsButtonRect ?? Rect.fromLTWH(size.width - 185, 24, 48, 48),
      message: context.l10n.likedFoodsTutorial,
      instruction: context.l10n.likedFoodsTutorialInstruction,
      onSkip: _skipLikedFoodsButtonTutorial,
      child: FeatureCoachOverlay(
        isVisible: _showPostSignupProfileTutorial && _userProfile.isLoggedIn,
        spotlightPadding: 4,
        spotlightBuilder: (size) =>
            _profileButtonRect ?? Rect.fromLTWH(size.width - 73, 24, 48, 48),
        message: context.l10n.menuTutorial,
        instruction: context.l10n.menuTutorialInstruction,
        onSkip: _openProfileMenu,
        child: FeatureCoachOverlay(
          isVisible: coreTutorialConfig != null,
          spotlightPadding: coreTutorialConfig?.spotlightPadding ?? 0,
          spotlightBuilder: (size) {
            if (coreTutorialConfig?.spotlightTarget ==
                RecommendationCoreTutorialTarget.searchButton) {
              return _searchButtonRect ??
                  Rect.fromLTWH(size.width - 132, 72, 48, 48);
            }
            return _recommendationCardRect ??
                Rect.fromLTWH(25, 145, size.width - 50, size.height - 235);
          },
          message: coreTutorialConfig?.message ?? '',
          instruction: coreTutorialConfig?.instruction,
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
                      onLikedFoodsPressed: _openLikedFoodsScreen,
                      onSearchPressed: _handleSearchPressed,
                      onLoginPressed: _handleLoginPressed,
                      onProfilePressed: _openProfileMenu,
                      onSearchRectChanged: (rect) {
                        if (mounted && _searchButtonRect != rect) {
                          setState(() => _searchButtonRect = rect);
                        }
                      },
                      onLikedFoodsRectChanged: (rect) {
                        if (mounted && _likedFoodsButtonRect != rect) {
                          setState(() => _likedFoodsButtonRect = rect);
                        }
                      },
                      onProfileRectChanged: (rect) {
                        if (mounted && _profileButtonRect != rect) {
                          setState(() => _profileButtonRect = rect);
                        }
                      },
                    ),
                    const SizedBox(height: 18),
                    Expanded(
                      child: _RecommendationBody(
                        isLoading: _recommendationController.isLoading,
                        errorMessage: _recommendationController.errorMessage,
                        hasFoods: _recommendationController.hasFoods,
                        onRetry: _loadRecommendedFoods,
                        child: recommendationContent,
                      ),
                    ),
                    const SizedBox(height: 16),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: List.generate(
                        _recommendationController.foods.length,
                        (index) => AnimatedContainer(
                          duration: const Duration(milliseconds: 180),
                          width: index == _recommendationController.currentIndex
                              ? 26
                              : 9,
                          height: 9,
                          margin: const EdgeInsets.symmetric(horizontal: 4),
                          decoration: BoxDecoration(
                            color:
                                index == _recommendationController.currentIndex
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
      ),
    );
  }
}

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
              isLoggedIn
                  ? context.l10n.rouletteTutorial
                  : context.l10n.loginBenefits,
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
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(Icons.favorite_rounded, color: AppColors.accent),
                  SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          context.l10n.rouletteTitle,
                          style: TextStyle(
                            color: AppColors.ink,
                            fontSize: 17,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                        SizedBox(height: 5),
                        Text(
                          context.l10n.rouletteBenefits,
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
              child: Text(
                isLoggedIn ? context.l10n.confirm : context.l10n.loginSignup,
              ),
            ),
            if (!isLoggedIn) ...[
              const SizedBox(height: 8),
              TextButton(
                onPressed: onConfirmPressed,
                child: Text(context.l10n.maybeLater),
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
          child: Padding(
            padding: EdgeInsets.symmetric(horizontal: 18, vertical: 12),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Icon(Icons.swipe_rounded, color: Colors.white, size: 23),
                SizedBox(width: 9),
                Flexible(
                  child: Text(
                    context.l10n.swipeHint,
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
        message: context.l10n.noRecommendation,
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
              Text(
                context.l10n.recommendationsUnavailable,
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
              FilledButton(onPressed: onRetry, child: Text(context.l10n.retry)),
            ],
          ),
        ),
      ),
    );
  }
}

class _RecommendationRefreshCard extends StatelessWidget {
  const _RecommendationRefreshCard();

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: AppColors.border),
        borderRadius: BorderRadius.circular(28),
      ),
      child: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.refresh_rounded, size: 40, color: AppColors.accent),
            SizedBox(height: 12),
            Text(context.l10n.refreshRecommendations),
          ],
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
      child: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            CircularProgressIndicator.adaptive(),
            SizedBox(height: 16),
            Text(
              context.l10n.recommendationsRefreshing,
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
