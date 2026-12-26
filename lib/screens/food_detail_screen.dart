import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

import 'dart:async';

import 'package:flutter/material.dart';

import '../utils/user_error_message.dart';
import '../app/app_constants.dart';
import '../controllers/food_detail_controller.dart';
import '../models/food_item.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../services/auth_flow.dart';
import '../widgets/ad_banner_view.dart';
import '../widgets/feature_coach_overlay.dart';
import '../widgets/login_prompt_sheet.dart';
import '../widgets/network_image_view.dart';
import 'tabs/food_info_tab.dart';
import 'tabs/mukbang_videos_tab.dart';
import 'tabs/recipe_tab.dart';

/// 선택한 음식의 이미지, 탭, 탭별 콘텐츠를 보여주는 상세 화면.
class FoodDetailScreen extends StatefulWidget {
  /// [food] 정보를 표시하는 상세 화면을 생성
  const FoodDetailScreen({
    required this.food,
    required this.userProfile,
    required this.foodRepository,
    required this.authRepository,
    this.showCoreTabTutorial = false,
    this.onCoreTabTutorialCompleted,
    this.showLikeTutorial = false,
    this.onLikeTutorialCompleted,
    this.onRegistrationCompleted,
    this.onUserProfileChanged,
    super.key,
  });

  /// 이 화면에 표시할 음식 정보.
  final FoodItem food;

  /// 좋아요 기능 사용 여부를 판단할 사용자 상태.
  final UserProfile userProfile;

  /// 먹방 영상 목록을 지연 조회할 저장소.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 상세 탭 핵심 기능 안내 표시 여부
  final bool showCoreTabTutorial;

  /// 상세 탭 핵심 기능 안내 완료 콜백
  final VoidCallback? onCoreTabTutorialCompleted;

  /// 좋아요 기능 안내 표시 여부
  final bool showLikeTutorial;

  /// 좋아요 기능 안내 완료 콜백
  final VoidCallback? onLikeTutorialCompleted;

  /// 상세 화면에서 회원가입을 마친 뒤 실행할 콜백
  final Future<void> Function()? onRegistrationCompleted;

  /// 기존 회원 로그인 직후 상위 화면에 사용자 상태를 전달하는 콜백
  final ValueChanged<UserProfile>? onUserProfileChanged;

  @override
  State<FoodDetailScreen> createState() => _FoodDetailScreenState();
}

class _FoodDetailScreenState extends State<FoodDetailScreen>
    with SingleTickerProviderStateMixin, LanguageAwareState<FoodDetailScreen> {
  late final TabController _tabController;
  late UserProfile _userProfile;
  late final FoodDetailController _detailController;
  late bool _showCoreTabTutorial;
  late bool _showLikeTutorial;
  Rect? _detailTabBarRect;
  Rect? _likeButtonRect;
  bool _contentReady = true;
  String? _languageLoadError;

  @override
  void onLanguageChanged() {
    setState(() {
      _contentReady = false;
      _languageLoadError = null;
    });
    _detailController.invalidateLanguage();
    unawaited(_loadFoodDetail());
    if (_tabController.index == 1) _detailController.loadMukbangVideos();
  }

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _detailController = FoodDetailController(
      foodRepository: widget.foodRepository,
      food: widget.food,
    )..addListener(_handleDetailChanged);
    _showCoreTabTutorial = widget.showCoreTabTutorial;
    _showLikeTutorial = widget.showLikeTutorial;
    _tabController = TabController(length: 3, vsync: this)
      ..addListener(_handleTabChanged);
    unawaited(_loadFoodDetail());
    if (_userProfile.isLoggedIn) {
      unawaited(_detailController.loadLikeStatus());
    }
  }

  @override
  void dispose() {
    _tabController.removeListener(_handleTabChanged);
    _tabController.dispose();
    _detailController
      ..removeListener(_handleDetailChanged)
      ..dispose();
    super.dispose();
  }

  void _handleDetailChanged() {
    if (mounted) {
      setState(() {});
    }
  }

  @override
  Widget build(BuildContext context) {
    if (!_contentReady) {
      return Scaffold(
        appBar: AppBar(title: Text(context.l10n.description)),
        body: Center(
          child: _detailController.isLoadingDetail
              ? const CircularProgressIndicator()
              : Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(_languageLoadError ?? context.l10n.foodDetailFailed),
                    FilledButton(
                      onPressed: _loadFoodDetail,
                      child: Text(context.l10n.retry),
                    ),
                  ],
                ),
        ),
      );
    }
    final food = _detailController.food;
    return FeatureCoachOverlay(
      isVisible: _showCoreTabTutorial || _showLikeTutorial,
      spotlightPadding: _showCoreTabTutorial ? 0 : 4,
      spotlightBuilder: (size) {
        if (_showCoreTabTutorial) {
          return _detailTabBarRect ??
              Rect.fromLTWH(16, size.height / 3 + 118, size.width - 32, 52);
        }
        return _likeButtonRect ??
            Rect.fromLTWH(size.width - 86, size.height / 3 + 12, 56, 56);
      },
      message: _showCoreTabTutorial
          ? context.l10n.detailTabTutorial
          : context.l10n.likeTutorial,
      instruction: _showCoreTabTutorial
          ? context.l10n.detailTabInstruction
          : context.l10n.loginTutorialInstruction,
      onSkip: () {
        if (_showCoreTabTutorial) {
          setState(() {
            _showCoreTabTutorial = false;
          });
          widget.onCoreTabTutorialCompleted?.call();
          return;
        }
        _completeLikeTutorial();
      },
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: Column(
          children: [
            SafeArea(
              bottom: false,
              child: SizedBox(
                height: 56,
                width: double.infinity,
                child: Align(
                  alignment: Alignment.centerLeft,
                  child: Padding(
                    padding: const EdgeInsets.only(left: 8),
                    child: IconButton(
                      onPressed: _closeDetail,
                      tooltip: context.l10n.back,
                      icon: const Icon(Icons.arrow_back_rounded),
                    ),
                  ),
                ),
              ),
            ),
            SizedBox(
              height: MediaQuery.sizeOf(context).height / 3,
              width: double.infinity,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  NetworkImageView(
                    url: food.imageUrl,
                    semanticLabel: food.name,
                  ),
                  Positioned(
                    right: 18,
                    bottom: 18,
                    child: CoachSpotlightTarget(
                      onRectChanged: (rect) {
                        if (mounted && _likeButtonRect != rect) {
                          setState(() => _likeButtonRect = rect);
                        }
                      },
                      child: _FoodLikeButton(
                        isLiked: _detailController.isLiked,
                        isBusy:
                            _detailController.isLoadingLikeStatus ||
                            _detailController.isUpdatingLike,
                        onPressed: _handleLikePressed,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 14, 16, 0),
                child: Column(
                  children: [
                    CoachSpotlightTarget(
                      onRectChanged: (rect) {
                        if (mounted && _detailTabBarRect != rect) {
                          setState(() => _detailTabBarRect = rect);
                        }
                      },
                      child: _FoodDetailTabBar(controller: _tabController),
                    ),
                    if (_detailController.isLoadingDetail) ...[
                      const SizedBox(height: 8),
                      const LinearProgressIndicator(minHeight: 2),
                    ],
                    const SizedBox(height: 14),
                    Expanded(
                      child: TabBarView(
                        controller: _tabController,
                        children: [
                          FoodInfoTab(food: food),
                          MukbangVideosTab(
                            videos: _detailController.mukbangVideos,
                            selectedSortOption:
                                _detailController.mukbangVideoSortOption,
                            isLoading: _detailController.isLoadingMukbangVideos,
                            isLoadingMore:
                                _detailController.isLoadingMoreMukbangVideos,
                            hasMore: _detailController.hasMoreMukbangVideos,
                            errorMessage: _detailController.mukbangVideosError,
                            onSortChanged:
                                _detailController.changeMukbangVideoSortOption,
                            onLoadMore: _detailController.loadMoreMukbangVideos,
                            onRetry: _detailController.retryMukbangVideos,
                          ),
                          RecipeTab(food: food),
                        ],
                      ),
                    ),
                    const AdBannerView(),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _loadFoodDetail() async {
    final generation = contentGeneration;
    try {
      await _detailController.loadFoodDetail();
      if (isCurrentContent(generation)) setState(() => _contentReady = true);
    } catch (error) {
      if (!isCurrentContent(generation)) {
        return;
      }
      if (!_contentReady) {
        setState(
          () => _languageLoadError = userErrorMessage(
            error,
            fallback: appL10n.foodDetailFailed,
          ),
        );
        return;
      }
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            userErrorMessage(error, fallback: appL10n.foodDetailFailed),
          ),
        ),
      );
    }
  }

  void _handleTabChanged() {
    if (_showCoreTabTutorial && _tabController.index != 0) {
      setState(() {
        _showCoreTabTutorial = false;
      });
      widget.onCoreTabTutorialCompleted?.call();
    }
    if (_tabController.index == 1) {
      _detailController.loadMukbangVideos();
    }
  }

  /// 좋아요 버튼 클릭을 처리.
  void _handleLikePressed() {
    _completeLikeTutorial();
    if (!_userProfile.isLoggedIn) {
      _openLoginPrompt();
      return;
    }
    if (_detailController.isUpdatingLike) {
      return;
    }
    unawaited(_toggleLike());
  }

  void _completeLikeTutorial() {
    if (!_showLikeTutorial) {
      return;
    }
    setState(() {
      _showLikeTutorial = false;
    });
    widget.onLikeTutorialCompleted?.call();
  }

  Future<void> _toggleLike() async {
    try {
      await _detailController.toggleLike();
    } catch (error) {
      if (!mounted) {
        return;
      }
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            userErrorMessage(error, fallback: appL10n.likeUpdateFailed),
          ),
        ),
      );
    }
  }

  /// SSO 로그인 버튼을 포함한 로그인 안내 모달을 열기
  Future<void> _openLoginPrompt() async {
    var didRegister = false;
    final profile = await showModalBottomSheet<UserProfile>(
      context: context,
      showDragHandle: true,
      builder: (sheetContext) {
        return LoginPromptSheet(
          consentRepository: widget.authRepository,
          onProviderPressed: (provider) async {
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
                  onRegistrationCompleted: () async {
                    didRegister = true;
                    await widget.onRegistrationCompleted?.call();
                  },
                );
            if (!mounted || profile == null || !dismissedForRegistration) {
              return profile;
            }
            Navigator.of(context).pop<UserProfile?>(profile);
            return null;
          },
        );
      },
    );
    if (!mounted || profile == null) {
      return;
    }
    if (didRegister) {
      Navigator.of(context).pop<UserProfile?>(profile);
      return;
    }
    setState(() {
      _userProfile = profile;
    });
    widget.onUserProfileChanged?.call(profile);
    _handleLikePressed();
  }

  void _closeDetail() {
    Navigator.of(
      context,
    ).pop<UserProfile?>(_userProfile.isLoggedIn ? _userProfile : null);
  }
}

class _FoodLikeButton extends StatelessWidget {
  const _FoodLikeButton({
    required this.isLiked,
    required this.isBusy,
    required this.onPressed,
  });

  final bool isLiked;
  final bool isBusy;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return IconButton(
      onPressed: isBusy ? null : onPressed,
      tooltip: context.l10n.foodLike,
      icon: DecoratedBox(
        decoration: const BoxDecoration(
          boxShadow: [
            BoxShadow(
              color: Color(0x55000000),
              blurRadius: 10,
              offset: Offset(0, 3),
            ),
          ],
        ),
        child: Icon(
          isLiked ? Icons.favorite_rounded : Icons.favorite_border_rounded,
          color: isLiked ? AppColors.accent : Colors.white,
          size: 31,
        ),
      ),
    );
  }
}

class _FoodDetailTabBar extends StatelessWidget {
  const _FoodDetailTabBar({required this.controller});

  final TabController controller;

  @override
  Widget build(BuildContext context) {
    final tabs = [
      context.l10n.description,
      context.l10n.videos,
      context.l10n.aiRecipe,
    ];
    return DecoratedBox(
      decoration: BoxDecoration(
        color: const Color(0xFFF0E8DC),
        borderRadius: BorderRadius.circular(8),
      ),
      child: AnimatedBuilder(
        animation: controller.animation ?? controller,
        builder: (context, _) {
          return Row(
            children: [
              for (var index = 0; index < tabs.length; index++)
                Expanded(
                  child: _FoodDetailTabButton(
                    label: tabs[index],
                    isSelected: controller.index == index,
                    onPressed: () => controller.animateTo(index),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

class _FoodDetailTabButton extends StatelessWidget {
  const _FoodDetailTabButton({
    required this.label,
    required this.isSelected,
    required this.onPressed,
  });

  final String label;
  final bool isSelected;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: isSelected ? Colors.white : Colors.transparent,
      borderRadius: BorderRadius.circular(7),
      elevation: isSelected ? 3 : 0,
      shadowColor: const Color(0x17000000),
      child: InkWell(
        onTap: onPressed,
        borderRadius: BorderRadius.circular(7),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 11),
          child: Center(
            child: FittedBox(
              fit: BoxFit.scaleDown,
              child: Text(
                label,
                maxLines: 1,
                style: TextStyle(
                  color: isSelected ? AppColors.ink : AppColors.muted,
                  fontSize: 14,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
