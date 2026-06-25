import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../widgets/network_image_view.dart';

/// 사용자가 좋아요 한 음식 목록을 표시하고 삭제할 수 있는 화면입니다.
class LikedFoodsScreen extends StatefulWidget {
  /// 좋아요 한 음식 목록 화면을 만듭니다.
  const LikedFoodsScreen({required this.initialFoods, super.key});

  /// 화면에 처음 표시할 좋아요 음식 목록입니다.
  final List<FoodItem> initialFoods;

  @override
  State<LikedFoodsScreen> createState() => _LikedFoodsScreenState();
}

class _LikedFoodsScreenState extends State<LikedFoodsScreen> {
  static const _pageSize = 2;

  late final List<FoodItem> _likedFoods;
  late final ScrollController _scrollController;
  late int _visibleItemCount;
  bool _isLoadingMore = false;

  bool get _hasMore => _visibleItemCount < _likedFoods.length;

  @override
  void initState() {
    super.initState();
    _likedFoods = List.of(widget.initialFoods);
    _visibleItemCount = _initialVisibleItemCount(_likedFoods.length);
    _scrollController = ScrollController()..addListener(_handleScroll);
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

    return Scaffold(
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
      body: _likedFoods.isEmpty
          ? const _EmptyLikedFoods()
          : ListView.separated(
              key: const ValueKey('likedFoodList'),
              controller: _scrollController,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
              itemCount: visibleFoods.length + (_isLoadingMore ? 1 : 0),
              separatorBuilder: (_, _) => const SizedBox(height: 12),
              itemBuilder: (context, index) {
                if (index >= visibleFoods.length) {
                  return const Padding(
                    padding: EdgeInsets.symmetric(vertical: 10),
                    child: Center(child: CircularProgressIndicator.adaptive()),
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
    );
  }

  /// 좋아요 음식 한 개를 목록에서 제거합니다.
  void _removeLikedFood(FoodItem food) {
    setState(() {
      _likedFoods.remove(food);
      if (_visibleItemCount > _likedFoods.length) {
        _visibleItemCount = _likedFoods.length;
      }
    });
  }

  /// 좋아요 음식 목록 전체를 제거합니다.
  void _clearLikedFoods() {
    setState(() {
      _likedFoods.clear();
      _visibleItemCount = 0;
    });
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
      _clearLikedFoods();
    }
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
