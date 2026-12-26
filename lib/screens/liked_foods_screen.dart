import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

import 'dart:async';

import 'package:flutter/material.dart';

import '../utils/user_error_message.dart';
import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../models/user_profile.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/network_image_view.dart';
import '../widgets/feature_coach_overlay.dart';
import '../widgets/roulette_icon.dart';
import 'liked_foods_roulette_screen.dart';

/// 사용자가 좋아요 한 음식 목록을 표시하고 삭제할 수 있는 화면.
class LikedFoodsScreen extends StatefulWidget {
  /// 좋아요 한 음식 목록 화면을 생성
  const LikedFoodsScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.showRouletteTutorial = false,
    this.onRouletteTutorialCompleted,
    super.key,
  });

  /// 좋아요 음식 데이터를 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 음식 상세 화면의 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 음식 상세 화면에 전달할 현재 사용자 정보.
  final UserProfile userProfile;

  /// 룰렛 진입 버튼 안내 표시 여부
  final bool showRouletteTutorial;

  /// 룰렛 진입 버튼 안내 완료 콜백
  final VoidCallback? onRouletteTutorialCompleted;

  @override
  State<LikedFoodsScreen> createState() => _LikedFoodsScreenState();
}

class _LikedFoodsScreenState extends State<LikedFoodsScreen>
    with LanguageAwareState<LikedFoodsScreen> {
  static const _pageSize = 2;

  List<FoodItem> _likedFoods = const [];
  late final ScrollController _scrollController;
  int _visibleItemCount = 0;
  bool _isLoading = false;
  bool _isLoadingMore = false;
  String? _loadError;
  Rect? _rouletteEntryRect;
  late bool _showRouletteTutorial;

  bool get _hasMore => _visibleItemCount < _likedFoods.length;

  @override
  void onLanguageChanged() {
    setState(() {
      _likedFoods = const [];
      _visibleItemCount = 0;
    });
    _loadLikedFoods();
  }

  @override
  void initState() {
    super.initState();
    _showRouletteTutorial = widget.showRouletteTutorial;
    _scrollController = ScrollController()..addListener(_handleScroll);
    _loadLikedFoods();
  }

  @override
  void dispose() {
    _scrollController
      ..removeListener(_handleScroll)
      ..dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final visibleFoods = _likedFoods.take(_visibleItemCount).toList();
    _loadMoreIfListCannotScroll();

    final showRouletteCoach = _showRouletteTutorial && _likedFoods.length >= 2;
    return FeatureCoachOverlay(
      isVisible: showRouletteCoach,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _rouletteEntryRect ?? Rect.fromLTWH(18, 118, size.width - 36, 78),
      message: context.l10n.rouletteTutorial,
      instruction: context.l10n.rouletteTutorialInstruction,
      onSkip: _completeRouletteTutorial,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: Text(
            context.l10n.likedFoods,
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
          actions: [
            TextButton(
              onPressed: _likedFoods.isEmpty ? null : _confirmClearLikedFoods,
              child: Text(
                context.l10n.removeAll,
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
            ),
            const SizedBox(width: 8),
          ],
        ),
        body: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(18, 8, 18, 12),
              child: CoachSpotlightTarget(
                onRectChanged: (rect) {
                  if (mounted && _rouletteEntryRect != rect) {
                    setState(() => _rouletteEntryRect = rect);
                  }
                },
                child: _RouletteEntryButton(
                  likedFoodCount: _likedFoods.length,
                  onPressed: _openRoulette,
                  onEmptyPressed:
                      !_isLoading &&
                          _loadError == null &&
                          _likedFoods.length < 2
                      ? _showInsufficientRouletteGuide
                      : null,
                ),
              ),
            ),
            Expanded(
              child: _isLoading
                  ? const Center(child: CircularProgressIndicator.adaptive())
                  : _loadError != null
                  ? _LikedFoodsError(
                      message: _loadError!,
                      onRetry: _loadLikedFoods,
                    )
                  : _likedFoods.isEmpty
                  ? const _EmptyLikedFoods()
                  : ListView.separated(
                      key: const ValueKey('likedFoodList'),
                      controller: _scrollController,
                      physics: const AlwaysScrollableScrollPhysics(),
                      padding: const EdgeInsets.fromLTRB(18, 0, 18, 28),
                      itemCount: visibleFoods.length + (_isLoadingMore ? 1 : 0),
                      separatorBuilder: (_, _) => const SizedBox(height: 12),
                      itemBuilder: (context, index) {
                        if (index >= visibleFoods.length) {
                          return const Padding(
                            padding: EdgeInsets.symmetric(vertical: 10),
                            child: Center(
                              child: CircularProgressIndicator.adaptive(),
                            ),
                          );
                        }

                        final food = visibleFoods[index];
                        return Dismissible(
                          key: ValueKey('likedFood-${food.name}'),
                          direction: DismissDirection.endToStart,
                          background: const _DeleteSwipeBackground(),
                          onDismissed: (_) => _removeLikedFood(food),
                          child: _LikedFoodCard(food: food),
                        );
                      },
                    ),
            ),
          ],
        ),
      ),
    );
  }

  void _completeRouletteTutorial() {
    if (!_showRouletteTutorial) {
      return;
    }
    setState(() {
      _showRouletteTutorial = false;
    });
    widget.onRouletteTutorialCompleted?.call();
  }

  /// 좋아요 음식 룰렛 화면으로 이동.
  void _openRoulette() {
    Navigator.of(context).push(
      createSlidePageRoute<UserProfile?>(
        LikedFoodsRouletteScreen(
          likedFoods: List.unmodifiable(_likedFoods),
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          userProfile: widget.userProfile,
          showTutorial: _showRouletteTutorial,
          onTutorialCompleted: _completeRouletteTutorial,
        ),
      ),
    );
  }

  /// 룰렛 후보가 부족할 때 좋아요 추가 안내를 표시.
  Future<void> _showInsufficientRouletteGuide() {
    return showDialog<void>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: Text(appL10n.addMoreLikedFoods),
          content: Text(appL10n.rouletteMinimumDescription),
          actions: [
            FilledButton(
              onPressed: () => Navigator.of(context).pop(),
              child: Text(appL10n.confirm),
            ),
          ],
        );
      },
    );
  }

  /// 좋아요 음식 한 개를 목록에서 제거.
  void _removeLikedFood(FoodItem food) {
    final removedIndex = _likedFoods.indexOf(food);
    setState(() {
      _likedFoods.remove(food);
      if (_visibleItemCount > _likedFoods.length) {
        _visibleItemCount = _likedFoods.length;
      }
    });

    unawaited(
      _applyRemoveLikedFood(
        widget.foodRepository.removeLikedFood(food),
        food: food,
        removedIndex: removedIndex,
      ),
    );
  }

  Future<void> _applyRemoveLikedFood(
    Future<void> removeFuture, {
    required FoodItem food,
    required int removedIndex,
  }) async {
    final generation = contentGeneration;
    try {
      await removeFuture;
    } catch (error) {
      // 즉시 실패해도 닫힌 Dismissible이 트리에서 제거된 뒤 목록 복원
      await WidgetsBinding.instance.endOfFrame;
      if (!mounted || !isCurrentContent(generation)) {
        return;
      }
      setState(() {
        final insertIndex = removedIndex.clamp(0, _likedFoods.length);
        _likedFoods = [
          ..._likedFoods.take(insertIndex),
          food,
          ..._likedFoods.skip(insertIndex),
        ];
        _visibleItemCount = _initialVisibleItemCount(_likedFoods.length);
      });
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            userErrorMessage(error, fallback: appL10n.likeRemoveFailed),
          ),
        ),
      );
    }
  }

  /// 좋아요 음식 목록 전체를 제거.
  Future<void> _clearLikedFoods() async {
    final generation = contentGeneration;
    final previousFoods = List<FoodItem>.of(_likedFoods);
    setState(() {
      _likedFoods.clear();
      _visibleItemCount = 0;
    });

    try {
      await Future.wait(
        previousFoods.map(
          (food) => widget.foodRepository.removeLikedFood(food),
        ),
      );
    } catch (error) {
      if (!mounted || !isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _likedFoods = previousFoods;
        _visibleItemCount = _initialVisibleItemCount(_likedFoods.length);
      });
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            userErrorMessage(error, fallback: appL10n.likeRemoveFailed),
          ),
        ),
      );
    }
  }

  /// 전체 삭제 전에 사용자 확인 모달을 표시.
  Future<void> _confirmClearLikedFoods() async {
    final shouldClear = await showDialog<bool>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: Text(appL10n.removeConfirmation),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: Text(appL10n.cancel),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
              ),
              child: Text(appL10n.removeAll),
            ),
          ],
        );
      },
    );

    if (shouldClear == true) {
      unawaited(_clearLikedFoods());
    }
  }

  void _loadLikedFoods() {
    setState(() {
      _isLoading = true;
      _loadError = null;
    });
    unawaited(_applyLikedFoods(widget.foodRepository.getLikedFoods()));
  }

  Future<void> _applyLikedFoods(Future<List<FoodItem>> foodsFuture) async {
    final generation = contentGeneration;
    try {
      final foods = await foodsFuture;
      if (!mounted || !isCurrentContent(generation)) {
        return;
      }
      _setLikedFoods(foods);
    } catch (error) {
      if (!isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _isLoading = false;
        _loadError = userErrorMessage(
          error,
          fallback: appL10n.likedFoodsFailed,
        );
      });
    }
  }

  void _setLikedFoods(List<FoodItem> foods) {
    setState(() {
      _likedFoods = foods;
      _visibleItemCount = _initialVisibleItemCount(_likedFoods.length);
      _isLoading = false;
      _loadError = null;
    });
  }

  int _initialVisibleItemCount(int totalCount) {
    if (totalCount < _pageSize) {
      return totalCount;
    }
    return _pageSize;
  }

  void _handleScroll() {
    if (!_scrollController.hasClients || !_hasMore || _isLoadingMore) {
      return;
    }

    final position = _scrollController.position;
    final shouldLoadMore = position.extentAfter < 160;
    if (shouldLoadMore) {
      _loadMore();
    }
  }

  void _loadMoreIfListCannotScroll() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted ||
          !_scrollController.hasClients ||
          !_hasMore ||
          _isLoadingMore) {
        return;
      }

      if (_scrollController.position.maxScrollExtent <= 0) {
        _loadMore();
      }
    });
  }

  Future<void> _loadMore() async {
    setState(() {
      _isLoadingMore = true;
    });

    // 현재는 목 데이터에서 다음 페이지 노출, Spring 연동 시 이 위치에서 API 호출
    await Future<void>.delayed(const Duration(milliseconds: 250));

    if (!mounted) {
      return;
    }

    setState(() {
      final nextCount = _visibleItemCount + _pageSize;
      _visibleItemCount = nextCount > _likedFoods.length
          ? _likedFoods.length
          : nextCount;
      _isLoadingMore = false;
    });
  }
}

class _RouletteEntryButton extends StatelessWidget {
  const _RouletteEntryButton({
    required this.likedFoodCount,
    required this.onPressed,
    required this.onEmptyPressed,
  });

  final int likedFoodCount;
  final VoidCallback onPressed;
  final VoidCallback? onEmptyPressed;

  @override
  Widget build(BuildContext context) {
    final enabled = likedFoodCount >= 2;
    final foregroundColor = enabled ? Colors.white : AppColors.muted;
    final backgroundColor = enabled ? AppColors.ink : AppColors.border;

    return Semantics(
      button: true,
      enabled: enabled,
      label: context.l10n.rouletteTitle,
      child: Material(
        color: backgroundColor,
        borderRadius: BorderRadius.circular(12),
        child: InkWell(
          key: const ValueKey('likedFoodsRouletteButton'),
          onTap: enabled ? onPressed : onEmptyPressed,
          borderRadius: BorderRadius.circular(12),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 15),
            child: Row(
              children: [
                RouletteIcon(color: foregroundColor),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        context.l10n.rouletteTitle,
                        style: TextStyle(
                          color: foregroundColor,
                          fontSize: 16,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        enabled
                            ? context.l10n.rouletteCandidateCount(
                                (likedFoodCount).toString(),
                              )
                            : context.l10n.rouletteMinimum,
                        style: TextStyle(
                          color: foregroundColor,
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
                  ),
                ),
                Icon(Icons.chevron_right_rounded, color: foregroundColor),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _LikedFoodCard extends StatelessWidget {
  const _LikedFoodCard({required this.food});

  final FoodItem food;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white,
      shape: RoundedRectangleBorder(
        side: const BorderSide(color: AppColors.border),
        borderRadius: BorderRadius.circular(8),
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(8),
        child: Row(
          children: [
            SizedBox(
              width: 132,
              height: 100,
              child: NetworkImageView(
                url: food.imageUrl,
                semanticLabel: food.name,
              ),
            ),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Text(
                  food.name,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: AppColors.ink,
                    fontSize: 18,
                    height: 1.25,
                    fontWeight: FontWeight.w900,
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _DeleteSwipeBackground extends StatelessWidget {
  const _DeleteSwipeBackground();

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: AppColors.accent,
        borderRadius: BorderRadius.circular(8),
      ),
      child: const Align(
        alignment: Alignment.centerRight,
        child: Padding(
          padding: EdgeInsets.only(right: 20),
          child: Icon(Icons.delete_rounded, color: Colors.white),
        ),
      ),
    );
  }
}

class _EmptyLikedFoods extends StatelessWidget {
  const _EmptyLikedFoods();

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.favorite_border_rounded, color: AppColors.muted, size: 42),
          SizedBox(height: 12),
          Text(
            context.l10n.noLikedFoods,
            style: TextStyle(
              color: AppColors.muted,
              fontSize: 16,
              fontWeight: FontWeight.w800,
            ),
          ),
          SizedBox(height: 6),
          Text(
            context.l10n.addLikedFoodsHint,
            style: TextStyle(color: AppColors.muted, fontSize: 13),
          ),
        ],
      ),
    );
  }
}

class _LikedFoodsError extends StatelessWidget {
  const _LikedFoodsError({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              context.l10n.likedFoodsUnavailable,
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
            const SizedBox(height: 16),
            FilledButton(onPressed: onRetry, child: Text(context.l10n.retry)),
          ],
        ),
      ),
    );
  }
}
