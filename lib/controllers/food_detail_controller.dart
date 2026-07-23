import 'package:flutter/foundation.dart';

import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';
import '../repositories/food_repository.dart';

class FoodDetailController extends ChangeNotifier {
  FoodDetailController({
    required FoodRepository foodRepository,
    required FoodItem food,
  }) : _foodRepository = foodRepository,
       _food = food;

  static const mukbangVideoPageSize = 10;

  final FoodRepository _foodRepository;

  FoodItem _food;
  bool _isLiked = false;
  bool _isLoadingDetail = false;
  bool _isLoadingLikeStatus = false;
  bool _isUpdatingLike = false;
  List<MukbangVideo> _mukbangVideos = const [];
  SortOption _mukbangVideoSortOption = SortOption.latest;
  int _mukbangVideoPage = 0;
  bool _hasLoadedMukbangVideos = false;
  bool _hasMoreMukbangVideos = true;
  bool _isLoadingMukbangVideos = false;
  bool _isLoadingMoreMukbangVideos = false;
  String? _mukbangVideosError;
  int _mukbangVideosRequestId = 0;
  bool _disposed = false;

  FoodItem get food => _food;
  bool get isLiked => _isLiked;
  bool get isLoadingDetail => _isLoadingDetail;
  bool get isLoadingLikeStatus => _isLoadingLikeStatus;
  bool get isUpdatingLike => _isUpdatingLike;
  List<MukbangVideo> get mukbangVideos => _mukbangVideos;
  SortOption get mukbangVideoSortOption => _mukbangVideoSortOption;
  bool get hasMoreMukbangVideos => _hasMoreMukbangVideos;
  bool get isLoadingMukbangVideos => _isLoadingMukbangVideos;
  bool get isLoadingMoreMukbangVideos => _isLoadingMoreMukbangVideos;
  String? get mukbangVideosError => _mukbangVideosError;

  Future<void> loadFoodDetail() async {
    if (_isLoadingDetail) return;
    _isLoadingDetail = true;
    notifyListeners();
    try {
      _food = await _foodRepository.getFoodDetail(_food);
    } finally {
      _isLoadingDetail = false;
      notifyListeners();
    }
  }

  Future<void> loadLikeStatus() async {
    _isLoadingLikeStatus = true;
    notifyListeners();
    try {
      final likedFoods = await _foodRepository.getLikedFoods();
      _isLiked = likedFoods.any((food) => food.id == _food.id);
    } catch (_) {
      // 좋아요 상태 조회 실패는 상세 화면 진입을 막지 않습니다.
    } finally {
      _isLoadingLikeStatus = false;
      notifyListeners();
    }
  }

  Future<void> toggleLike() async {
    if (_isUpdatingLike) return;
    final previousValue = _isLiked;
    _isLiked = !previousValue;
    _isUpdatingLike = true;
    notifyListeners();
    try {
      if (_isLiked) {
        await _foodRepository.addLikedFood(_food);
      } else {
        await _foodRepository.removeLikedFood(_food);
      }
    } catch (_) {
      _isLiked = previousValue;
      rethrow;
    } finally {
      _isUpdatingLike = false;
      notifyListeners();
    }
  }

  void loadMukbangVideos() {
    if (_hasLoadedMukbangVideos || _isLoadingMukbangVideos) return;
    _loadMukbangVideosPage(reset: true);
  }

  void loadMoreMukbangVideos() {
    if (!_hasLoadedMukbangVideos ||
        !_hasMoreMukbangVideos ||
        _isLoadingMukbangVideos ||
        _isLoadingMoreMukbangVideos) {
      return;
    }
    _loadMukbangVideosPage(reset: false);
  }

  void retryMukbangVideos() {
    _hasLoadedMukbangVideos = false;
    _hasMoreMukbangVideos = true;
    _mukbangVideoPage = 0;
    _mukbangVideosError = null;
    notifyListeners();
    loadMukbangVideos();
  }

  void changeMukbangVideoSortOption(SortOption sortOption) {
    if (_mukbangVideoSortOption == sortOption) return;
    // 진행 중인 이전 정렬 요청을 무효화해 새 목록 덮어쓰기 방지
    _mukbangVideosRequestId += 1;
    _mukbangVideoSortOption = sortOption;
    _mukbangVideos = const [];
    _mukbangVideoPage = 0;
    _hasLoadedMukbangVideos = false;
    _hasMoreMukbangVideos = true;
    _isLoadingMukbangVideos = false;
    _isLoadingMoreMukbangVideos = false;
    _mukbangVideosError = null;
    notifyListeners();
    loadMukbangVideos();
  }

  void _loadMukbangVideosPage({required bool reset}) {
    final page = reset ? 0 : _mukbangVideoPage;
    final requestId = ++_mukbangVideosRequestId;
    if (reset) {
      _isLoadingMukbangVideos = true;
    } else {
      _isLoadingMoreMukbangVideos = true;
    }
    _mukbangVideosError = null;
    notifyListeners();
    _applyMukbangVideos(
      _foodRepository.getMukbangVideos(
        _food,
        sortOption: _mukbangVideoSortOption,
        page: page,
        size: mukbangVideoPageSize,
      ),
      reset: reset,
      page: page,
      requestId: requestId,
    );
  }

  Future<void> _applyMukbangVideos(
    Future<List<MukbangVideo>> videosFuture, {
    required bool reset,
    required int page,
    required int requestId,
  }) async {
    try {
      final videos = await videosFuture;
      // 정렬 변경이나 재요청 뒤 늦게 도착한 응답 무시
      if (requestId != _mukbangVideosRequestId) return;
      _mukbangVideos = reset ? videos : [..._mukbangVideos, ...videos];
      _mukbangVideoPage = page + 1;
      _hasLoadedMukbangVideos = true;
      _hasMoreMukbangVideos = videos.length == mukbangVideoPageSize;
      _mukbangVideosError = null;
    } catch (error) {
      if (requestId != _mukbangVideosRequestId) return;
      _mukbangVideosError = error.toString();
    } finally {
      // 오래된 요청이 최신 요청의 로딩 표시를 종료하지 않도록 차단
      if (requestId == _mukbangVideosRequestId) {
        _isLoadingMukbangVideos = false;
        _isLoadingMoreMukbangVideos = false;
        notifyListeners();
      }
    }
  }

  @override
  void notifyListeners() {
    if (!_disposed) {
      super.notifyListeners();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
