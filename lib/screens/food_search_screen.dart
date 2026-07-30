import 'dart:async';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/recommendation_option.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/food_search_history_repository.dart';
import '../widgets/search_option_dropdown.dart';
import '../utils/idempotent_event_delivery_tracker.dart';
import 'food_detail_screen.dart';

/// 전체 음식 목록을 이름과 옵션으로 검색하는 전용 화면입니다.
class FoodSearchScreen extends StatefulWidget {
  /// 음식 검색 화면을 만듭니다.
  const FoodSearchScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    super.key,
  });

  /// 음식 검색과 상세 조회를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 상세 화면 인증 동작에 사용할 저장소입니다.
  final AuthRepository authRepository;

  /// 현재 사용자 상태입니다.
  final UserProfile userProfile;

  @override
  State<FoodSearchScreen> createState() => _FoodSearchScreenState();
}

class _FoodSearchScreenState extends State<FoodSearchScreen> {
  final TextEditingController _searchController = TextEditingController();
  final FocusNode _searchFocusNode = FocusNode();
  int _searchRequestId = 0;

  FoodSearchOptions? _options;
  UserProfile? _userProfile;
  Set<String> _selectedCuisineTypeCodes = const {};
  Set<String> _selectedCategoryCodes = const {};
  Set<String> _selectedTagCodes = const {};
  List<FoodItem> _foods = const [];
  String? _optionsErrorMessage;
  String? _searchErrorMessage;
  bool _isLoadingOptions = true;
  bool _isLoadingFoods = false;
  bool _hasExecutedSearch = false;
  String? _searchSessionId;
  final IdempotentEventDeliveryTracker<int> _selectionDeliveryTracker =
      IdempotentEventDeliveryTracker<int>();

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _searchController.addListener(_scheduleSearch);
    unawaited(_loadInitialData());
  }

  @override
  void dispose() {
    _searchController.removeListener(_scheduleSearch);
    _searchController.dispose();
    _searchFocusNode.dispose();
    super.dispose();
  }

  Future<void> _loadInitialData() async {
    setState(() {
      _isLoadingOptions = true;
      _isLoadingFoods = false;
      _optionsErrorMessage = null;
      _searchErrorMessage = null;
    });

    try {
      final options = await widget.foodRepository.getFoodSearchOptions();
      if (!mounted) {
        return;
      }
      setState(() {
        _options = options;
        _isLoadingOptions = false;
      });
    } on FoodApiException catch (error) {
      _showOptionsError(error.message);
    } catch (error) {
      _showOptionsError(error.toString());
    }
  }

  void _showOptionsError(String message) {
    if (!mounted) {
      return;
    }
    setState(() {
      _optionsErrorMessage = message;
      _isLoadingOptions = false;
      _isLoadingFoods = false;
    });
  }

  void _showSearchError(String message) {
    if (!mounted) {
      return;
    }
    setState(() {
      _searchErrorMessage = message;
      _foods = const [];
      _isLoadingFoods = false;
      _hasExecutedSearch = true;
    });
  }

  void _scheduleSearch() {
    _resetSearchResult();
  }

  Future<void> _searchFoods({bool confirmed = false}) async {
    if (!_hasSearchCondition) {
      setState(() {
        _foods = const [];
        _searchErrorMessage = null;
        _isLoadingFoods = false;
        _hasExecutedSearch = false;
      });
      return;
    }

    final requestId = ++_searchRequestId;
    setState(() {
      _isLoadingFoods = true;
      _searchErrorMessage = null;
      _hasExecutedSearch = true;
    });

    try {
      final filter = FoodSearchFilter(
        query: _searchController.text,
        cuisineTypeCodes: _selectedCuisineTypeCodes.toList(),
        categoryCodes: _selectedCategoryCodes.toList(),
        tagCodes: _selectedTagCodes.toList(),
      );
      final foods = await widget.foodRepository.searchFoods(filter);
      if (!mounted || requestId != _searchRequestId) {
        return;
      }
      setState(() {
        _foods = foods;
        _isLoadingFoods = false;
        _searchSessionId = null;
        _selectionDeliveryTracker.clear();
      });
      if (confirmed &&
          (_userProfile ?? widget.userProfile).isLoggedIn &&
          widget.foodRepository is FoodSearchHistoryRepository) {
        try {
          final record =
              await (widget.foodRepository as FoodSearchHistoryRepository)
                  .recordFoodSearch(filter: filter, resultCount: foods.length);
          if (mounted && requestId == _searchRequestId) {
            setState(() => _searchSessionId = record.searchSessionId);
          }
        } catch (_) {
          // 이력 저장 실패는 검색 결과 표시를 막지 않습니다.
        }
      }
    } on FoodApiException catch (error) {
      if (!mounted || requestId != _searchRequestId) {
        return;
      }
      _showSearchError(error.message);
    } catch (error) {
      if (!mounted || requestId != _searchRequestId) {
        return;
      }
      _showSearchError(error.toString());
    }
  }

  void _confirmSearch(String _) {
    _confirmCurrentConditions();
  }

  void _confirmCurrentConditions() {
    _searchFocusNode.unfocus();
    unawaited(_searchFoods(confirmed: true));
  }

  void _toggleCuisineType(String code) {
    _changeFilter(() {
      _selectedCuisineTypeCodes = _toggleCode(_selectedCuisineTypeCodes, code);
    });
  }

  void _toggleCategory(String code) {
    _changeFilter(() {
      _selectedCategoryCodes = _toggleCode(_selectedCategoryCodes, code);
    });
  }

  void _toggleTag(String code) {
    _changeFilter(() {
      _selectedTagCodes = _toggleCode(_selectedTagCodes, code);
    });
  }

  void _changeFilter(VoidCallback change) {
    _searchRequestId += 1;
    setState(() {
      change();
      _foods = const [];
      _searchErrorMessage = null;
      _isLoadingFoods = false;
      _hasExecutedSearch = false;
      _searchSessionId = null;
      _selectionDeliveryTracker.clear();
    });
  }

  void _resetSearchResult() {
    _searchRequestId += 1;
    setState(() {
      _foods = const [];
      _searchErrorMessage = null;
      _isLoadingFoods = false;
      _hasExecutedSearch = false;
      _searchSessionId = null;
      _selectionDeliveryTracker.clear();
    });
  }

  Set<String> _toggleCode(Set<String> selectedCodes, String code) {
    final nextCodes = Set<String>.of(selectedCodes);
    if (!nextCodes.remove(code)) {
      nextCodes.add(code);
    }
    return nextCodes;
  }

  Future<void> _openFoodDetail(FoodItem food) async {
    final sessionId = _searchSessionId;
    if (sessionId != null &&
        widget.foodRepository is FoodSearchHistoryRepository) {
      final position = _foods.indexWhere(
        (candidate) => candidate.id == food.id,
      );
      if (position >= 0) {
        unawaited(
          _selectionDeliveryTracker
              .deliver(
                position,
                (eventId) =>
                    (widget.foodRepository as FoodSearchHistoryRepository)
                        .recordFoodSelection(
                          searchSessionId: sessionId,
                          eventId: eventId,
                          foodId: food.id,
                          position: position,
                        ),
              )
              .catchError((_) {}),
        );
      }
    }
    final profile = await Navigator.of(context).push<UserProfile?>(
      MaterialPageRoute<UserProfile?>(
        builder: (_) => FoodDetailScreen(
          food: food,
          userProfile: _userProfile ?? widget.userProfile,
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
  }

  bool get _hasSearchCondition =>
      _searchController.text.trim().isNotEmpty ||
      _selectedCuisineTypeCodes.isNotEmpty ||
      _selectedCategoryCodes.isNotEmpty ||
      _selectedTagCodes.isNotEmpty;

  @override
  Widget build(BuildContext context) {
    final options = _options;
    return Scaffold(
      backgroundColor: Colors.white,
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(24, 12, 24, 32),
          children: [
            _SearchTopBar(
              controller: _searchController,
              focusNode: _searchFocusNode,
              onBackPressed: () => Navigator.of(context).pop(_userProfile),
              onSubmitted: _confirmSearch,
            ),
            const SizedBox(height: 20),
            if (_isLoadingOptions)
              const _SearchLoading()
            else if (_optionsErrorMessage != null)
              _SearchError(
                message: _optionsErrorMessage!,
                onRetry: _loadInitialData,
              )
            else if (options != null) ...[
              _FilterSection(
                options: options,
                selectedCuisineTypeCodes: _selectedCuisineTypeCodes,
                selectedCategoryCodes: _selectedCategoryCodes,
                selectedTagCodes: _selectedTagCodes,
                onCuisineTypeSelected: _toggleCuisineType,
                onCategorySelected: _toggleCategory,
                onTagSelected: _toggleTag,
              ),
              if (_hasSearchCondition) ...[
                const SizedBox(height: 18),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    key: const ValueKey('confirmFoodSearchButton'),
                    onPressed: _isLoadingFoods
                        ? null
                        : _confirmCurrentConditions,
                    icon: const Icon(Icons.search_rounded),
                    label: const Text('이 조건으로 검색'),
                  ),
                ),
                if (_hasExecutedSearch) ...[
                  const SizedBox(height: 18),
                  const Divider(height: 1, color: AppColors.divider),
                  const SizedBox(height: 18),
                  _FoodResultSection(
                    isLoading: _isLoadingFoods,
                    errorMessage: _searchErrorMessage,
                    foods: _foods,
                    onRetry: _searchFoods,
                    onFoodSelected: _openFoodDetail,
                  ),
                ],
              ],
            ],
          ],
        ),
      ),
    );
  }
}

class _SearchTopBar extends StatelessWidget {
  const _SearchTopBar({
    required this.controller,
    required this.focusNode,
    required this.onBackPressed,
    required this.onSubmitted,
  });

  static const double _iconSize = 24;
  static const double _backButtonSize = 32;

  final TextEditingController controller;
  final FocusNode focusNode;
  final VoidCallback onBackPressed;
  final ValueChanged<String> onSubmitted;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        IconButton(
          tooltip: '뒤로가기',
          onPressed: onBackPressed,
          padding: EdgeInsets.zero,
          constraints: const BoxConstraints.tightFor(
            width: _backButtonSize,
            height: _backButtonSize,
          ),
          icon: const Icon(Icons.arrow_back_rounded, size: _iconSize),
        ),
        const SizedBox(width: 2),
        Expanded(
          child: SizedBox(
            height: 54,
            child: TextField(
              controller: controller,
              focusNode: focusNode,
              textInputAction: TextInputAction.search,
              onSubmitted: onSubmitted,
              decoration: InputDecoration(
                hintText: '음식 이름을 입력하세요.',
                prefixIcon: const Icon(Icons.search_rounded, size: _iconSize),
                filled: true,
                fillColor: const Color(0xFFF0F0F0),
                contentPadding: const EdgeInsets.symmetric(horizontal: 18),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(999),
                  borderSide: BorderSide.none,
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _FilterSection extends StatelessWidget {
  const _FilterSection({
    required this.options,
    required this.selectedCuisineTypeCodes,
    required this.selectedCategoryCodes,
    required this.selectedTagCodes,
    required this.onCuisineTypeSelected,
    required this.onCategorySelected,
    required this.onTagSelected,
  });

  final FoodSearchOptions options;
  final Set<String> selectedCuisineTypeCodes;
  final Set<String> selectedCategoryCodes;
  final Set<String> selectedTagCodes;
  final ValueChanged<String> onCuisineTypeSelected;
  final ValueChanged<String> onCategorySelected;
  final ValueChanged<String> onTagSelected;

  @override
  Widget build(BuildContext context) {
    final selectedCuisineTypes = _selectedOptions(
      options.cuisineTypes,
      selectedCuisineTypeCodes,
    );
    final selectedCategories = _selectedOptions(
      options.categories,
      selectedCategoryCodes,
    );
    final selectedTags = options.tags
        .where((option) => selectedTagCodes.contains(option.code))
        .toList();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SearchOptionDropdown(
          label: '요리 유형',
          options: options.cuisineTypes,
          selectedCodes: selectedCuisineTypeCodes,
          closeOnSelect: false,
          onSelected: onCuisineTypeSelected,
        ),
        if (selectedCuisineTypes.isNotEmpty) ...[
          const SizedBox(height: 8),
          SearchOptionChips(
            options: selectedCuisineTypes,
            onDeleted: onCuisineTypeSelected,
          ),
        ],
        const SizedBox(height: 12),
        SearchOptionDropdown(
          label: '카테고리',
          options: options.categories,
          selectedCodes: selectedCategoryCodes,
          closeOnSelect: false,
          onSelected: onCategorySelected,
        ),
        if (selectedCategories.isNotEmpty) ...[
          const SizedBox(height: 8),
          SearchOptionChips(
            options: selectedCategories,
            onDeleted: onCategorySelected,
          ),
        ],
        const SizedBox(height: 12),
        SearchOptionDropdown(
          label: '태그',
          options: options.tags,
          selectedCodes: selectedTagCodes,
          closeOnSelect: false,
          onSelected: onTagSelected,
        ),
        if (selectedTags.isNotEmpty) ...[
          const SizedBox(height: 8),
          SearchOptionChips(options: selectedTags, onDeleted: onTagSelected),
        ],
      ],
    );
  }

  List<RecommendationOption> _selectedOptions(
    List<RecommendationOption> options,
    Set<String> codes,
  ) {
    return options.where((option) => codes.contains(option.code)).toList();
  }
}

class _FoodResultSection extends StatelessWidget {
  const _FoodResultSection({
    required this.isLoading,
    required this.errorMessage,
    required this.foods,
    required this.onRetry,
    required this.onFoodSelected,
  });

  final bool isLoading;
  final String? errorMessage;
  final List<FoodItem> foods;
  final VoidCallback onRetry;
  final ValueChanged<FoodItem> onFoodSelected;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        if (isLoading)
          const _SearchLoading()
        else if (errorMessage != null)
          _SearchError(message: errorMessage!, onRetry: onRetry)
        else if (foods.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 28),
            child: Center(
              child: Text(
                '검색 결과가 없습니다.',
                style: TextStyle(fontWeight: FontWeight.w700),
              ),
            ),
          )
        else
          ...foods.map((food) {
            return Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: _FoodResultCard(
                food: food,
                onPressed: () => onFoodSelected(food),
              ),
            );
          }),
      ],
    );
  }
}

class _FoodResultCard extends StatelessWidget {
  const _FoodResultCard({required this.food, required this.onPressed});

  final FoodItem food;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return Material(
      key: ValueKey('foodSearchResult-${food.name}'),
      color: Colors.white,
      borderRadius: BorderRadius.circular(8),
      child: InkWell(
        onTap: onPressed,
        borderRadius: BorderRadius.circular(8),
        child: Ink(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            border: Border.all(color: AppColors.border),
            borderRadius: BorderRadius.circular(8),
          ),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      food.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontSize: 18,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      _subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        color: AppColors.muted,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right_rounded, color: AppColors.muted),
            ],
          ),
        ),
      ),
    );
  }

  String get _subtitle {
    if (food.category.isEmpty) {
      return food.cuisineType;
    }
    return '${food.cuisineType} · ${food.category}';
  }
}

class _SearchLoading extends StatelessWidget {
  const _SearchLoading();

  @override
  Widget build(BuildContext context) {
    return const Padding(
      padding: EdgeInsets.symmetric(vertical: 28),
      child: Center(child: CircularProgressIndicator.adaptive()),
    );
  }
}

class _SearchError extends StatelessWidget {
  const _SearchError({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Text(
          message,
          textAlign: TextAlign.center,
          style: const TextStyle(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 12),
        FilledButton(onPressed: onRetry, child: const Text('다시 시도')),
      ],
    );
  }
}
