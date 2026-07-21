import 'dart:async';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/auth_provider.dart';
import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';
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

/// 선택한 음식의 이미지, 탭, 탭별 콘텐츠를 보여주는 상세 화면입니다.
class FoodDetailScreen extends StatefulWidget {
  /// [food] 정보를 표시하는 상세 화면을 만듭니다.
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
    super.key,
  });

  /// 이 화면에 표시할 음식 정보입니다.
  final FoodItem food;

  /// 좋아요 기능 사용 여부를 판단할 사용자 상태입니다.
  final UserProfile userProfile;

  /// 먹방 영상 목록을 지연 조회할 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  final bool showCoreTabTutorial;

  final VoidCallback? onCoreTabTutorialCompleted;

  final bool showLikeTutorial;

  final VoidCallback? onLikeTutorialCompleted;

  final Future<void> Function()? onRegistrationCompleted;

  @override
  State<FoodDetailScreen> createState() => _FoodDetailScreenState();
}

class _FoodDetailScreenState extends State<FoodDetailScreen>
    with SingleTickerProviderStateMixin {
  static const _mukbangVideoPageSize = 10;

  late final TabController _tabController;
  late UserProfile _userProfile;
  late FoodItem _food;
  bool _isLiked = false;
  bool _isLoadingDetail = false;
  bool _isLoadingLikeStatus = false;
  bool _isUpdatingLike = false;
  late bool _showCoreTabTutorial;
  late bool _showLikeTutorial;
  final GlobalKey _detailTabBarKey = GlobalKey();
  Rect? _detailTabBarRect;
  bool _tabBarMeasurementScheduled = false;
  final GlobalKey _likeButtonKey = GlobalKey();
  Rect? _likeButtonRect;
  bool _likeButtonMeasurementScheduled = false;
  List<MukbangVideo> _mukbangVideos = const [];
  SortOption _mukbangVideoSortOption = SortOption.latest;
  int _mukbangVideoPage = 0;
  bool _hasLoadedMukbangVideos = false;
  bool _hasMoreMukbangVideos = true;
  bool _isLoadingMukbangVideos = false;
  bool _isLoadingMoreMukbangVideos = false;
  String? _mukbangVideosError;

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _food = widget.food;
    _showCoreTabTutorial = widget.showCoreTabTutorial;
    _showLikeTutorial = widget.showLikeTutorial;
    _tabController = TabController(length: 3, vsync: this)
      ..addListener(_handleTabChanged);
    _loadFoodDetail();
    _loadLikeStatus();
  }

  @override
  void dispose() {
    _tabController.removeListener(_handleTabChanged);
    _tabController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final food = _food;
    if (_showCoreTabTutorial) {
      _scheduleDetailTabBarMeasurement();
    } else if (_showLikeTutorial) {
      _scheduleLikeButtonMeasurement();
    }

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
          ? '상세 탭을 직접 눌러보세요'
          : '하트를 눌러 마음에 드는 음식을 저장해보세요',
      instruction: _showCoreTabTutorial
          ? '먹방 영상이나 AI 간단 레시피 탭을 선택해 주세요.'
          : '로그인이 필요하면 기존 로그인 안내가 이어집니다.',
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
                      tooltip: '뒤로가기',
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
                    child: KeyedSubtree(
                      key: _likeButtonKey,
                      child: _FoodLikeButton(
                        isLiked: _isLiked,
                        isBusy: _isLoadingLikeStatus || _isUpdatingLike,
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
                    KeyedSubtree(
                      key: _detailTabBarKey,
                      child: _FoodDetailTabBar(controller: _tabController),
                    ),
                    if (_isLoadingDetail) ...[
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
                            videos: _mukbangVideos,
                            selectedSortOption: _mukbangVideoSortOption,
                            isLoading: _isLoadingMukbangVideos,
                            isLoadingMore: _isLoadingMoreMukbangVideos,
                            hasMore: _hasMoreMukbangVideos,
                            errorMessage: _mukbangVideosError,
                            onSortChanged: _changeMukbangVideoSortOption,
                            onLoadMore: _loadMoreMukbangVideos,
                            onRetry: _retryMukbangVideos,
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

  void _scheduleDetailTabBarMeasurement() {
    if (_tabBarMeasurementScheduled) {
      return;
    }
    _tabBarMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _tabBarMeasurementScheduled = false;
      final renderObject = _detailTabBarKey.currentContext?.findRenderObject();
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
      if (_detailTabBarRect == nextRect) {
        return;
      }
      setState(() {
        _detailTabBarRect = nextRect;
      });
    });
  }

  void _scheduleLikeButtonMeasurement() {
    if (_likeButtonMeasurementScheduled) {
      return;
    }
    _likeButtonMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _likeButtonMeasurementScheduled = false;
      final renderObject = _likeButtonKey.currentContext?.findRenderObject();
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
      if (_likeButtonRect == nextRect) {
        return;
      }
      setState(() {
        _likeButtonRect = nextRect;
      });
    });
  }

  void _loadFoodDetail() {
    if (_isLoadingDetail) {
      return;
    }

    final result = widget.foodRepository.getFoodDetail(widget.food);
    if (result is Future<FoodItem>) {
      setState(() {
        _isLoadingDetail = true;
      });
      unawaited(_applyFoodDetail(result));
      return;
    }

    setState(() {
      _food = result;
    });
  }

  Future<void> _applyFoodDetail(Future<FoodItem> foodFuture) async {
    try {
      final food = await foodFuture;
      if (!mounted) {
        return;
      }
      setState(() {
        _food = food;
        _isLoadingDetail = false;
      });
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _isLoadingDetail = false;
      });
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.toString())));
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
      _loadMukbangVideos();
    }
  }

  void _loadMukbangVideos() {
    if (_hasLoadedMukbangVideos || _isLoadingMukbangVideos) {
      return;
    }

    _loadMukbangVideosPage(reset: true);
  }

  void _loadMoreMukbangVideos() {
    if (!_hasLoadedMukbangVideos ||
        !_hasMoreMukbangVideos ||
        _isLoadingMukbangVideos ||
        _isLoadingMoreMukbangVideos) {
      return;
    }

    _loadMukbangVideosPage(reset: false);
  }

  void _loadMukbangVideosPage({required bool reset}) {
    final page = reset ? 0 : _mukbangVideoPage;
    final result = widget.foodRepository.getMukbangVideos(
      _food,
      sortOption: _mukbangVideoSortOption,
      page: page,
      size: _mukbangVideoPageSize,
    );
    if (result is Future<List<MukbangVideo>>) {
      setState(() {
        if (reset) {
          _isLoadingMukbangVideos = true;
        } else {
          _isLoadingMoreMukbangVideos = true;
        }
        _mukbangVideosError = null;
      });
      unawaited(_applyMukbangVideos(result, reset: reset, page: page));
      return;
    }

    _setMukbangVideos(result, reset: reset, page: page);
  }

  Future<void> _applyMukbangVideos(
    Future<List<MukbangVideo>> videosFuture, {
    required bool reset,
    required int page,
  }) async {
    try {
      final videos = await videosFuture;
      if (!mounted) {
        return;
      }
      _setMukbangVideos(videos, reset: reset, page: page);
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _isLoadingMukbangVideos = false;
        _isLoadingMoreMukbangVideos = false;
        _mukbangVideosError = error.toString();
      });
    }
  }

  void _setMukbangVideos(
    List<MukbangVideo> videos, {
    required bool reset,
    required int page,
  }) {
    setState(() {
      _mukbangVideos = reset ? videos : [..._mukbangVideos, ...videos];
      _mukbangVideoPage = page + 1;
      _hasLoadedMukbangVideos = true;
      _hasMoreMukbangVideos = videos.length == _mukbangVideoPageSize;
      _isLoadingMukbangVideos = false;
      _isLoadingMoreMukbangVideos = false;
      _mukbangVideosError = null;
    });
  }

  void _retryMukbangVideos() {
    setState(() {
      _hasLoadedMukbangVideos = false;
      _hasMoreMukbangVideos = true;
      _mukbangVideoPage = 0;
      _mukbangVideosError = null;
    });
    _loadMukbangVideos();
  }

  void _changeMukbangVideoSortOption(SortOption sortOption) {
    if (_mukbangVideoSortOption == sortOption) {
      return;
    }

    setState(() {
      _mukbangVideoSortOption = sortOption;
      _mukbangVideos = const [];
      _mukbangVideoPage = 0;
      _hasLoadedMukbangVideos = false;
      _hasMoreMukbangVideos = true;
      _mukbangVideosError = null;
    });

    if (_tabController.index == 1) {
      _loadMukbangVideos();
    }
  }

  /// 좋아요 버튼 클릭을 처리합니다.
  void _handleLikePressed() {
    _completeLikeTutorial();
    if (!_userProfile.isLoggedIn) {
      _openLoginPrompt();
      return;
    }
    if (_isUpdatingLike) {
      return;
    }

    final nextValue = !_isLiked;
    setState(() {
      _isLiked = nextValue;
      _isUpdatingLike = true;
    });

    final result = nextValue
        ? widget.foodRepository.addLikedFood(widget.food)
        : widget.foodRepository.removeLikedFood(widget.food);
    if (result is Future<void>) {
      unawaited(_applyLikeChange(result, rollbackValue: !nextValue));
      return;
    }

    setState(() {
      _isUpdatingLike = false;
    });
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

  Future<void> _applyLikeChange(
    Future<void> likeFuture, {
    required bool rollbackValue,
  }) async {
    try {
      await likeFuture;
      if (!mounted) {
        return;
      }
      setState(() {
        _isUpdatingLike = false;
      });
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _isLiked = rollbackValue;
        _isUpdatingLike = false;
      });
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.toString())));
    }
  }

  void _loadLikeStatus() {
    if (!_userProfile.isLoggedIn) {
      return;
    }

    final result = widget.foodRepository.getLikedFoods();
    if (result is Future<List<FoodItem>>) {
      setState(() {
        _isLoadingLikeStatus = true;
      });
      unawaited(_applyLikeStatus(result));
      return;
    }

    _setLikeStatus(result);
  }

  Future<void> _applyLikeStatus(Future<List<FoodItem>> likedFoodsFuture) async {
    try {
      final likedFoods = await likedFoodsFuture;
      if (!mounted) {
        return;
      }
      _setLikeStatus(likedFoods);
    } catch (_) {
      if (!mounted) {
        return;
      }
      setState(() {
        _isLoadingLikeStatus = false;
      });
    }
  }

  void _setLikeStatus(List<FoodItem> likedFoods) {
    setState(() {
      _isLiked = likedFoods.any((food) => food.id == widget.food.id);
      _isLoadingLikeStatus = false;
    });
  }

  /// SSO 로그인 버튼을 포함한 로그인 안내 모달을 엽니다.
  void _openLoginPrompt() {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (context) {
        return LoginPromptSheet(onProviderPressed: _handleAuthProviderPressed);
      },
    );
  }

  Future<void> _handleAuthProviderPressed(AuthProvider provider) async {
    Navigator.of(context).pop();

    var didRegister = false;
    final profile =
        await AuthFlow(
          authRepository: widget.authRepository,
          foodRepository: widget.foodRepository,
        ).signInWithProvider(
          context,
          provider,
          onRegistrationCompleted: () async {
            didRegister = true;
            await widget.onRegistrationCompleted?.call();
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
      tooltip: '음식 좋아요',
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

  static const _tabs = ['설명', '먹방 영상', 'AI 간단 레시피'];

  final TabController controller;

  @override
  Widget build(BuildContext context) {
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
              for (var index = 0; index < _tabs.length; index++)
                Expanded(
                  child: _FoodDetailTabButton(
                    label: _tabs[index],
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
