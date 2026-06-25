import 'package:flutter/material.dart';

import '../../app/app_constants.dart';
import '../../models/sort_option.dart';
import '../../models/user_recipe.dart';
import '../../widgets/media_list_card.dart';
import '../../widgets/sort_option_selector.dart';

/// 사용자 레시피 게시물을 세로 목록으로 보여주는 탭 콘텐츠입니다.
class UserRecipesTab extends StatefulWidget {
  /// [recipes] 목록을 표시하는 사용자 레시피 탭을 만듭니다.
  const UserRecipesTab({required this.recipes, super.key});

  /// 선택한 음식에 대해 표시할 사용자 레시피 목록입니다.
  final List<UserRecipe> recipes;

  @override
  State<UserRecipesTab> createState() => _UserRecipesTabState();
}

class _UserRecipesTabState extends State<UserRecipesTab> {
  static const _pageSize = 2;

  SortOption _selectedSortOption = SortOption.latest;
  late final ScrollController _scrollController;
  late int _visibleItemCount;
  bool _isLoadingMore = false;

  bool get _hasMore => _visibleItemCount < widget.recipes.length;

  @override
  void initState() {
    super.initState();
    _visibleItemCount = _initialVisibleItemCount(widget.recipes.length);
    _scrollController = ScrollController()..addListener(_handleScroll);
  }

  @override
  void didUpdateWidget(covariant UserRecipesTab oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.recipes != widget.recipes) {
      _visibleItemCount = _initialVisibleItemCount(widget.recipes.length);
    }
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
    final visibleRecipes = widget.recipes.take(_visibleItemCount).toList();
    _loadMoreIfListCannotScroll();

    return Column(
      children: [
        SortOptionSelector(
          selectedOption: _selectedSortOption,
          onChanged: (option) {
            setState(() {
              _selectedSortOption = option;
              _visibleItemCount = _initialVisibleItemCount(
                widget.recipes.length,
              );
            });
          },
        ),
        const SizedBox(height: 12),
        Expanded(
          child: Stack(
            children: [
              ListView.separated(
                key: const ValueKey('userRecipeList'),
                controller: _scrollController,
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.only(bottom: 96),
                itemCount: visibleRecipes.length + (_isLoadingMore ? 1 : 0),
                separatorBuilder: (_, _) => const SizedBox(height: 12),
                itemBuilder: (context, index) {
                  if (index >= visibleRecipes.length) {
                    return const Padding(
                      padding: EdgeInsets.symmetric(vertical: 10),
                      child: Center(
                        child: CircularProgressIndicator.adaptive(),
                      ),
                    );
                  }

                  final recipe = visibleRecipes[index];
                  return MediaListCard(
                    thumbnailUrl: recipe.thumbnailUrl,
                    title: recipe.title,
                    authorName: recipe.userName,
                    dateText: recipe.postedAgo,
                    likes: recipe.likes,
                    views: recipe.views,
                  );
                },
              ),
              Positioned(
                right: 0,
                bottom: 18,
                child: FloatingActionButton.extended(
                  onPressed: _handlePostRecipePressed,
                  backgroundColor: AppColors.ink,
                  foregroundColor: Colors.white,
                  icon: const Icon(Icons.edit_rounded),
                  label: const Text(
                    '레시피 게시',
                    style: TextStyle(fontWeight: FontWeight.w900),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  /// 레시피 게시 화면 연결 전까지 사용하는 임시 버튼 동작입니다.
  void _handlePostRecipePressed() {
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('레시피 게시 화면은 준비 중입니다.')));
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
      _visibleItemCount = nextCount > widget.recipes.length
          ? widget.recipes.length
          : nextCount;
      _isLoadingMore = false;
    });
  }
}
