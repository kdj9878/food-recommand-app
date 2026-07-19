import 'dart:async';

import 'package:flutter/material.dart';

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

/// 사용자가 좋아요 한 음식 목록을 표시하고 삭제할 수 있는 화면입니다.
class LikedFoodsScreen extends StatefulWidget {
  /// 좋아요 한 음식 목록 화면을 만듭니다.
  const LikedFoodsScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.showRouletteTutorial = false,
    this.onRouletteTutorialCompleted,
    super.key,
  });

  /// 좋아요 음식 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 음식 상세 화면의 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 음식 상세 화면에 전달할 현재 사용자 정보입니다.
  final UserProfile userProfile;

  final bool showRouletteTutorial;

  final VoidCallback? onRouletteTutorialCompleted;

  @override
  State<LikedFoodsScreen> createState() => _LikedFoodsScreenState();
}

class _LikedFoodsScreenState extends State<LikedFoodsScreen> {
  static const _pageSize = 2;

  List<FoodItem> _likedFoods = const [];
  late final ScrollController _scrollController;
  int _visibleItemCount = 0;
  bool _isLoading = false;
  bool _isLoadingMore = false;
  String? _loadError;
  final GlobalKey _rouletteEntryKey = GlobalKey();
  Rect? _rouletteEntryRect;
  bool _rouletteEntryMeasurementScheduled = false;
  late bool _showRouletteTutorial;

  bool get _hasMore => _visibleItemCount < _likedFoods.length;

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
    if (showRouletteCoach) {
      _scheduleRouletteEntryMeasurement();
    }
    return FeatureCoachOverlay(
      isVisible: showRouletteCoach,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _rouletteEntryRect ?? Rect.fromLTWH(18, 118, size.width - 36, 78),
      message: '좋아요 음식으로 룰렛을 돌려보세요',
      instruction: '룰렛 영역을 눌러 실제 추첨 화면으로 이동해 주세요.',
      onSkip: _completeRouletteTutorial,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: const Text(
            '좋아요 한 음식',
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
          actions: [
            TextButton(
              onPressed: _likedFoods.isEmpty ? null : _confirmClearLikedFoods,
              child: const Text(
                '전체 삭제',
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
              child: KeyedSubtree(
                key: _rouletteEntryKey,
                child: _RouletteEntryButton(
                  likedFoodCount: _likedFoods.length,
                  onPressed: _openRoulette,
                  onEmptyPressed:
                      !_isLoading && _loadError == null && _likedFoods.isEmpty
                      ? _showEmptyRouletteGuide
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

  void _scheduleRouletteEntryMeasurement() {
    if (_rouletteEntryMeasurementScheduled) {
      return;
    }
    _rouletteEntryMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _rouletteEntryMeasurementScheduled = false;
      final renderObject = _rouletteEntryKey.currentContext?.findRenderObject();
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
      if (_rouletteEntryRect == nextRect) {
        return;
      }
      setState(() {
        _rouletteEntryRect = nextRect;
      });
    });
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

  /// 좋아요 음식 룰렛 화면으로 이동합니다.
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

  /// 룰렛 후보가 없을 때 좋아요 추가 안내를 표시합니다.
  Future<void> _showEmptyRouletteGuide() {
    return showDialog<void>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text('좋아요 한 음식을 추가해 주세요'),
          content: const Text('룰렛을 돌리려면 음식 상세 화면에서 좋아요를 먼저 추가해 주세요.'),
          actions: [
            FilledButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('확인'),
            ),
          ],
        );
      },
    );
  }

  /// 좋아요 음식 한 개를 목록에서 제거합니다.
  void _removeLikedFood(FoodItem food) {
    final removedIndex = _likedFoods.indexOf(food);
    setState(() {
      _likedFoods.remove(food);
      if (_visibleItemCount > _likedFoods.length) {
        _visibleItemCount = _likedFoods.length;
      }
    });

    final result = widget.foodRepository.removeLikedFood(food);
    if (result is Future<void>) {
      unawaited(
        _applyRemoveLikedFood(result, food: food, removedIndex: removedIndex),
      );
    }
  }

  Future<void> _applyRemoveLikedFood(
    Future<void> removeFuture, {
    required FoodItem food,
    required int removedIndex,
  }) async {
    try {
      await removeFuture;
    } catch (error) {
      if (!mounted) {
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
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.toString())));
    }
  }

  /// 좋아요 음식 목록 전체를 제거합니다.
  Future<void> _clearLikedFoods() async {
    final previousFoods = List<FoodItem>.of(_likedFoods);
    setState(() {
      _likedFoods.clear();
      _visibleItemCount = 0;
    });

    try {
      await Future.wait(
        previousFoods.map(
          (food) =>
              Future<void>.value(widget.foodRepository.removeLikedFood(food)),
        ),
      );
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _likedFoods = previousFoods;
        _visibleItemCount = _initialVisibleItemCount(_likedFoods.length);
      });
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.toString())));
    }
  }

  /// 전체 삭제 전에 사용자 확인 모달을 표시합니다.
  Future<void> _confirmClearLikedFoods() async {
    final shouldClear = await showDialog<bool>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text('정말로 삭제하시겠습니까?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: const Text('취소'),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
              ),
              child: const Text('전체 삭제'),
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
    final result = widget.foodRepository.getLikedFoods();
    if (result is Future<List<FoodItem>>) {
      setState(() {
        _isLoading = true;
        _loadError = null;
      });
      unawaited(_applyLikedFoods(result));
      return;
    }

    _setLikedFoods(result);
  }

  Future<void> _applyLikedFoods(Future<List<FoodItem>> foodsFuture) async {
    try {
      final foods = await foodsFuture;
      if (!mounted) {
        return;
      }
      _setLikedFoods(foods);
    } catch (error) {
      if (!mounted) {
        return;
      }
      setState(() {
        _isLoading = false;
        _loadError = error.toString();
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

    // 현재는 목 데이터에서 다음 페이지를 노출합니다. Spring 연동 시 이 위치에서 API를 호출합니다.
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
      label: '좋아요 음식 룰렛',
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
                        '좋아요 음식 룰렛',
                        style: TextStyle(
                          color: foregroundColor,
                          fontSize: 16,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        enabled
                            ? '$likedFoodCount개의 음식 중 하나를 골라드려요'
                            : '좋아요 한 음식이 2개 이상 필요해요',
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
    return const Center(
      child: Text(
        '좋아요 한 음식이 없습니다.',
        style: TextStyle(
          color: AppColors.muted,
          fontSize: 16,
          fontWeight: FontWeight.w800,
        ),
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
            const Text(
              '좋아요 한 음식을 불러올 수 없습니다.',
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
            FilledButton(onPressed: onRetry, child: const Text('다시 시도')),
          ],
        ),
      ),
    );
  }
}
