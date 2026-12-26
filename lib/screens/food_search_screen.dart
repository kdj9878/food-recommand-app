import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

import 'dart:async';

import 'package:flutter/material.dart';

import '../utils/user_error_message.dart';
import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/recommendation_option.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/food_search_history_repository.dart';
import '../widgets/search_option_selector.dart';
import '../utils/idempotent_event_delivery_tracker.dart';
import 'food_detail_screen.dart';

/// 전체 음식 목록을 이름과 옵션으로 검색하는 전용 화면.
class FoodSearchScreen extends StatefulWidget {
  /// 음식 검색 화면을 생성
  const FoodSearchScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.historyUsageConsented = false,
    this.onUserProfileChanged,
    super.key,
  });

  /// 음식 검색과 상세 조회를 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 상세 화면 인증 동작에 사용할 저장소.
  final AuthRepository authRepository;

  /// 현재 사용자 상태.
  final UserProfile userProfile;

  /// 현재 정책에 대한 검색·행동 이력 활용 동의 여부
  final bool historyUsageConsented;

  /// 상세 화면의 기존 회원 로그인 직후 상위 화면에 사용자 상태를 전달하는 콜백
  final ValueChanged<UserProfile>? onUserProfileChanged;

  @override
  State<FoodSearchScreen> createState() => _FoodSearchScreenState();
}

class _FoodSearchScreenState extends State<FoodSearchScreen>
    with LanguageAwareState<FoodSearchScreen> {
  final TextEditingController _searchController = TextEditingController();
  final FocusNode _searchFocusNode = FocusNode();
  String _lastSearchText = '';
  int _searchRequestId = 0;
  int _countRequestId = 0;
  int _optionsRequestId = 0;
  Timer? _countTimer;
  int? _matchingCount;
  bool _isLoadingCount = false;
  bool _countFailed = false;
  // 별도 모달 route에 선택·건수 상태 변경 전달
  final ValueNotifier<int> _filterRevision = ValueNotifier(0);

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
  BuildContext? _filterSheetContext;
  final IdempotentEventDeliveryTracker<int> _selectionDeliveryTracker =
      IdempotentEventDeliveryTracker<int>();

  /// 열린 필터를 닫고 이전 결과·검색 세션을 폐기한 뒤 새 언어 옵션을 재조회
  ///
  /// 검색 입력·선택 코드는 유지하며 음식 검색은 다음 명시적 확정 때 실행
  /// 진행 중인 이전 옵션·건수·검색 응답은 요청 세대로 적용 차단
  @override
  void onLanguageChanged() {
    final sheet = _filterSheetContext;
    _filterSheetContext = null;
    if (sheet != null &&
        sheet.mounted &&
        ModalRoute.of(sheet)?.isCurrent == true) {
      // 이전 언어의 옵션 라벨을 보관한 필터는 선택 코드를 유지한 채 닫기
      Navigator.of(sheet).pop();
    }
    _resetSearchResult();
    setState(() => _options = null);
    unawaited(_loadInitialData());
  }

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _searchController.addListener(_scheduleSearch);
    unawaited(_loadInitialData());
  }

  @override
  void dispose() {
    _countTimer?.cancel();
    _filterRevision.dispose();
    _searchController.removeListener(_scheduleSearch);
    _searchController.dispose();
    _searchFocusNode.dispose();
    super.dispose();
  }

  /// 검색 옵션만 먼저 조회하고 사용자가 검색을 확정하기 전까지 결과는 조회하지 않음
  ///
  /// 옵션 조회 실패와 음식 검색 실패를 별도 상태로 관리해 옵션 재시도가 기존
  /// 검색 결과 상태를 잘못 재사용하지 않게 함
  Future<void> _loadInitialData() async {
    final requestId = ++_optionsRequestId;
    setState(() {
      _isLoadingOptions = true;
      _isLoadingFoods = false;
      _optionsErrorMessage = null;
      _searchErrorMessage = null;
    });

    try {
      final options = await widget.foodRepository.getFoodSearchOptions();
      if (!mounted || requestId != _optionsRequestId) {
        return;
      }
      setState(() {
        _options = options;
        _isLoadingOptions = false;
      });
    } on FoodApiException catch (error) {
      if (requestId != _optionsRequestId) return;
      _showOptionsError(error.message);
    } catch (error) {
      if (requestId != _optionsRequestId) return;
      _showOptionsError(
        userErrorMessage(error, fallback: appL10n.searchOptionsFailed),
      );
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
    final text = _searchController.text;
    if (text == _lastSearchText) return;
    _lastSearchText = text;
    _resetSearchResult();
  }

  FoodSearchFilter get _currentFilter => FoodSearchFilter(
    query: _searchController.text,
    cuisineTypeCodes: _selectedCuisineTypeCodes.toList(),
    categoryCodes: _selectedCategoryCodes.toList(),
    tagCodes: _selectedTagCodes.toList(),
  );

  /// 조건 변경 즉시 이전 건수를 숨기고 연속 입력이 멈춘 뒤 건수만 조회
  ///
  /// 검색 이력을 기록하지 않으며 최신 조건의 응답만 반영
  void _scheduleCount({bool immediately = false}) {
    _countTimer?.cancel();
    final requestId = ++_countRequestId;
    setState(() {
      _matchingCount = null;
      _countFailed = false;
      _isLoadingCount = _hasSearchCondition;
    });
    _filterRevision.value += 1;
    if (!_hasSearchCondition) return;
    final filter = _currentFilter;
    if (immediately) {
      unawaited(_loadCount(requestId, filter));
    } else {
      _countTimer = Timer(const Duration(milliseconds: 300), () {
        unawaited(_loadCount(requestId, filter));
      });
    }
  }

  Future<void> _loadCount(int requestId, FoodSearchFilter filter) async {
    try {
      final count = await widget.foodRepository.countFoods(filter);
      if (!mounted || requestId != _countRequestId) return;
      setState(() {
        _matchingCount = count;
        _isLoadingCount = false;
      });
      _filterRevision.value += 1;
    } catch (_) {
      if (!mounted || requestId != _countRequestId) return;
      setState(() {
        _countFailed = true;
        _isLoadingCount = false;
      });
      _filterRevision.value += 1;
    }
  }

  /// 사용자가 확정하거나 재시도한 검색 조건으로 음식을 조회하고 회원 이력도 저장
  ///
  /// 요청 ID가 최신인 응답만 화면에 적용해 조건 변경 전 응답이 현재
  /// 결과를 덮어쓰는 것을 차단 이력 저장 실패는 결과 표시와 분리함
  Future<void> _searchFoods() async {
    if (!_hasSearchCondition) {
      // 빈 조건으로 전체 음식이 노출되지 않도록 미검색 초기 상태로 복원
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
      final filter = _currentFilter;
      final foods = await widget.foodRepository.searchFoods(filter);
      if (!mounted || requestId != _searchRequestId) {
        // 화면 종료 또는 조건 변경 뒤 도착한 오래된 검색 응답은 폐기
        return;
      }
      setState(() {
        _foods = foods;
        _isLoadingFoods = false;
        _searchSessionId = null;
        _selectionDeliveryTracker.clear();
      });
      if ((_userProfile ?? widget.userProfile).isLoggedIn &&
          widget.historyUsageConsented &&
          widget.foodRepository is FoodSearchHistoryRepository) {
        // 명시적으로 확정한 회원 검색만 개인화 학습용 검색 세션으로 기록
        try {
          final record =
              await (widget.foodRepository as FoodSearchHistoryRepository)
                  .recordFoodSearch(filter: filter, resultCount: foods.length);
          if (mounted && requestId == _searchRequestId) {
            setState(
              () => _searchSessionId = record.recorded
                  ? record.searchSessionId
                  : null,
            );
          }
        } catch (_) {
          // 행동 이력 장애가 사용자의 검색 기능까지 실패시키지 않도록 분리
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
      _showSearchError(
        userErrorMessage(error, fallback: appL10n.searchResultsFailed),
      );
    }
  }

  void _confirmSearch(String _) {
    _confirmCurrentConditions();
  }

  /// 현재 검색 조건을 확정하고 키보드를 닫은 뒤 결과 조회를 시작
  void _confirmCurrentConditions() {
    _searchFocusNode.unfocus();
    if (_countTimer?.isActive ?? false) {
      _scheduleCount(immediately: true);
    }
    unawaited(_searchFoods());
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

  /// 필터 변경을 적용하고 기존 결과와 검색 세션의 선택 추적 상태를 무효화
  ///
  /// 필터 선택만으로 검색을 실행하지 않으며 사용자가 다시 확정해야 새 결과가
  /// 표시됨
  void _changeFilter(VoidCallback change) {
    // 진행 중 요청이 완료돼도 변경 전 조건의 결과를 적용하지 못하도록 무효화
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
    _scheduleCount(immediately: true);
  }

  /// 검색어 변경 시 기존 결과와 확정 검색 세션을 초기화
  ///
  /// 입력만으로 자동 검색하지 않고 검색 버튼을 누르기 전까지 미검색 상태를 유지함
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
    _scheduleCount();
  }

  /// 선택된 필터 코드 집합에서 코드를 추가하거나 제거한 새 집합을 반환
  Set<String> _toggleCode(Set<String> selectedCodes, String code) {
    final nextCodes = Set<String>.of(selectedCodes);
    if (!nextCodes.remove(code)) {
      nextCodes.add(code);
    }
    return nextCodes;
  }

  /// 선택 이벤트를 비동기로 기록한 뒤 음식 상세 화면을 표시
  ///
  /// 확정 검색 세션이 있을 때만 결과 위치와 음식 ID를 기록함 이벤트 전송
  /// 실패는 상세 화면 진입을 막지 않으며, 저장소의 임시 큐가 후속 재전송을 담당함
  Future<void> _openFoodDetail(FoodItem food) async {
    final sessionId = _searchSessionId;
    if (sessionId != null &&
        widget.foodRepository is FoodSearchHistoryRepository) {
      final position = _foods.indexWhere(
        (candidate) => candidate.id == food.id,
      );
      if (position >= 0) {
        // 분석 이벤트 응답을 기다리지 않고 사용자가 즉시 상세 화면으로 이동하게 함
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
          onUserProfileChanged: (profile) {
            if (!mounted) return;
            setState(() => _userProfile = profile);
            widget.onUserProfileChanged?.call(profile);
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

  bool get _hasSearchCondition =>
      _searchController.text.trim().isNotEmpty ||
      _selectedCuisineTypeCodes.isNotEmpty ||
      _selectedCategoryCodes.isNotEmpty ||
      _selectedTagCodes.isNotEmpty;

  String get _countLabel => !_hasSearchCondition
      ? appL10n.chooseSearchConditions
      : _isLoadingCount
      ? appL10n.countLoading
      : _countFailed
      ? appL10n.countUnavailable
      : appL10n.matchingCount((_matchingCount ?? 0).toString());

  /// 독립 스크롤 목록에서 필터를 즉시 적용하고 최신 건수를 함께 표시
  ///
  /// 완료·닫기·외부 터치·뒤로가기로 닫아도 선택값 유지, 검색 실행과 이력 기록은 생략
  Future<void> _openFilter({
    required String label,
    required List<RecommendationOption> options,
    required Set<String> Function() selectedCodes,
    required ValueChanged<String> onSelected,
  }) async {
    _searchFocusNode.unfocus();
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      showDragHandle: true,
      builder: (sheetContext) {
        _filterSheetContext = sheetContext;
        return FractionallySizedBox(
          heightFactor: 0.8,
          child: SafeArea(
            top: false,
            child: ValueListenableBuilder<int>(
              valueListenable: _filterRevision,
              builder: (_, revision, child) => Column(
                children: [
                  Padding(
                    padding: const EdgeInsets.fromLTRB(24, 0, 12, 8),
                    child: Row(
                      children: [
                        Expanded(
                          child: Text(
                            appL10n.selectLabel((label).toString()),
                            style: Theme.of(sheetContext).textTheme.titleLarge,
                          ),
                        ),
                        IconButton(
                          tooltip: appL10n.close,
                          onPressed: () => Navigator.pop(sheetContext),
                          icon: const Icon(Icons.close_rounded),
                        ),
                      ],
                    ),
                  ),
                  Expanded(
                    child: Scrollbar(
                      child: ListView.builder(
                        key: const ValueKey('filterOptionList'),
                        itemCount: options.length,
                        itemBuilder: (_, index) {
                          final option = options[index];
                          return CheckboxListTile(
                            key: ValueKey('filterOption-${option.code}'),
                            title: Text(option.name),
                            value: selectedCodes().contains(option.code),
                            onChanged: (_) => onSelected(option.code),
                          );
                        },
                      ),
                    ),
                  ),
                  const Divider(height: 1),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(24, 12, 24, 12),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Semantics(liveRegion: true, child: Text(_countLabel)),
                        if (_countFailed)
                          TextButton(
                            onPressed: () => _scheduleCount(immediately: true),
                            child: Text(appL10n.retryCount),
                          ),
                        const SizedBox(height: 8),
                        SizedBox(
                          width: double.infinity,
                          child: FilledButton(
                            onPressed: () => Navigator.pop(sheetContext),
                            child: Text(appL10n.selectionDone),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
    _filterSheetContext = null;
  }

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
                onOpenCuisineType: () => _openFilter(
                  label: context.l10n.cuisineType,
                  options: options.cuisineTypes,
                  selectedCodes: () => _selectedCuisineTypeCodes,
                  onSelected: _toggleCuisineType,
                ),
                onOpenCategory: () => _openFilter(
                  label: context.l10n.category,
                  options: options.categories,
                  selectedCodes: () => _selectedCategoryCodes,
                  onSelected: _toggleCategory,
                ),
                onOpenTag: () => _openFilter(
                  label: context.l10n.tags,
                  options: options.tags,
                  selectedCodes: () => _selectedTagCodes,
                  onSelected: _toggleTag,
                ),
              ),
              if (_hasSearchCondition && _hasExecutedSearch) ...[
                const SizedBox(height: 18),
                const Divider(height: 1, color: AppColors.divider),
                const SizedBox(height: 18),
                _FoodResultSection(
                  isLoading: _isLoadingFoods,
                  errorMessage: _searchErrorMessage,
                  foods: _foods,
                  onRetry: _confirmCurrentConditions,
                  onFoodSelected: _openFoodDetail,
                ),
              ],
            ],
          ],
        ),
      ),
      bottomNavigationBar:
          options != null &&
              !_isLoadingOptions &&
              _optionsErrorMessage == null &&
              _hasSearchCondition
          ? SafeArea(
              top: false,
              child: Padding(
                padding: EdgeInsets.fromLTRB(
                  24,
                  8,
                  24,
                  12 + MediaQuery.viewInsetsOf(context).bottom,
                ),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (_countFailed) Text(_countLabel),
                    if (_countFailed)
                      TextButton(
                        onPressed: () => _scheduleCount(immediately: true),
                        child: Text(context.l10n.retryCount),
                      ),
                    Semantics(
                      liveRegion: true,
                      child: SizedBox(
                        width: double.infinity,
                        child: FilledButton.icon(
                          key: const ValueKey('confirmFoodSearchButton'),
                          onPressed: _isLoadingFoods
                              ? null
                              : _confirmCurrentConditions,
                          icon: const Icon(Icons.search_rounded),
                          label: Text(
                            _isLoadingCount
                                ? context.l10n.countLoading
                                : _countFailed
                                ? context.l10n.searchWithConditions
                                : context.l10n.searchFoodCount(
                                    (_matchingCount ?? 0).toString(),
                                  ),
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            )
          : null,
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
          tooltip: context.l10n.back,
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
                hintText: context.l10n.foodNameHint,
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
    required this.onOpenCuisineType,
    required this.onOpenCategory,
    required this.onOpenTag,
  });

  final FoodSearchOptions options;
  final Set<String> selectedCuisineTypeCodes;
  final Set<String> selectedCategoryCodes;
  final Set<String> selectedTagCodes;
  final ValueChanged<String> onCuisineTypeSelected;
  final ValueChanged<String> onCategorySelected;
  final ValueChanged<String> onTagSelected;
  final VoidCallback onOpenCuisineType;
  final VoidCallback onOpenCategory;
  final VoidCallback onOpenTag;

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
        SearchOptionSelector(
          label: context.l10n.cuisineType,
          options: options.cuisineTypes,
          selectedCodes: selectedCuisineTypeCodes,
          onPressed: onOpenCuisineType,
        ),
        if (selectedCuisineTypes.isNotEmpty) ...[
          const SizedBox(height: 8),
          SearchOptionChips(
            options: selectedCuisineTypes,
            onDeleted: onCuisineTypeSelected,
          ),
        ],
        const SizedBox(height: 12),
        SearchOptionSelector(
          label: context.l10n.category,
          options: options.categories,
          selectedCodes: selectedCategoryCodes,
          onPressed: onOpenCategory,
        ),
        if (selectedCategories.isNotEmpty) ...[
          const SizedBox(height: 8),
          SearchOptionChips(
            options: selectedCategories,
            onDeleted: onCategorySelected,
          ),
        ],
        const SizedBox(height: 12),
        SearchOptionSelector(
          label: context.l10n.tags,
          options: options.tags,
          selectedCodes: selectedTagCodes,
          onPressed: onOpenTag,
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
          Padding(
            padding: EdgeInsets.symmetric(vertical: 28),
            child: Center(
              child: Text(
                context.l10n.noSearchResults,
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
        FilledButton(onPressed: onRetry, child: Text(context.l10n.retry)),
      ],
    );
  }
}
