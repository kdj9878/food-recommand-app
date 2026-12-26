import '../l10n/l10n.dart';

import 'package:flutter/foundation.dart';

import '../utils/user_error_message.dart';
import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';
import '../repositories/food_repository.dart';

/// 음식 상세 정보, 좋아요 상태, 먹방 영상 페이지 상태를 관리
class FoodDetailController extends ChangeNotifier {
  /// [foodRepository]와 최초 [food]를 사용하는 상세 화면 상태 생성
  FoodDetailController({
    required FoodRepository foodRepository,
    required FoodItem food,
  }) : _foodRepository = foodRepository,
       _food = food;

  /// 먹방 영상 API를 한 번에 조회하는 개수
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
  int _detailRequestId = 0;

  /// 현재 상세 화면에 표시하는 음식
  FoodItem get food => _food;

  /// 현재 음식의 좋아요 여부
  bool get isLiked => _isLiked;

  /// 음식 상세 정보 조회 진행 여부
  bool get isLoadingDetail => _isLoadingDetail;

  /// 좋아요 상태 조회 진행 여부
  bool get isLoadingLikeStatus => _isLoadingLikeStatus;

  /// 좋아요 변경 요청 진행 여부
  bool get isUpdatingLike => _isUpdatingLike;

  /// 현재까지 조회한 먹방 영상 목록
  List<MukbangVideo> get mukbangVideos => _mukbangVideos;

  /// 먹방 영상 목록에 적용한 정렬 기준
  SortOption get mukbangVideoSortOption => _mukbangVideoSortOption;

  /// 추가로 조회할 먹방 영상 페이지 존재 여부
  bool get hasMoreMukbangVideos => _hasMoreMukbangVideos;

  /// 첫 먹방 영상 페이지 조회 진행 여부
  bool get isLoadingMukbangVideos => _isLoadingMukbangVideos;

  /// 다음 먹방 영상 페이지 조회 진행 여부
  bool get isLoadingMoreMukbangVideos => _isLoadingMoreMukbangVideos;

  /// 먹방 영상 조회 실패 메시지
  String? get mukbangVideosError => _mukbangVideosError;

  /// 새 언어로 다시 조회하기 위해 진행 중인 상세·영상 응답을 무효화하는 작업
  void invalidateLanguage() {
    _detailRequestId++;
    _isLoadingDetail = false;
    _mukbangVideosRequestId++;
    _mukbangVideos = const [];
    _mukbangVideoPage = 0;
    _hasLoadedMukbangVideos = false;
    _hasMoreMukbangVideos = true;
    _isLoadingMukbangVideos = false;
    _isLoadingMoreMukbangVideos = false;
    _mukbangVideosError = null;
    notifyListeners();
  }

  /// 최신 음식 상세 정보를 조회해 현재 모델을 갱신
  Future<void> loadFoodDetail() async {
    if (_isLoadingDetail) return;
    final requestId = ++_detailRequestId;
    _isLoadingDetail = true;
    notifyListeners();
    try {
      final food = await _foodRepository.getFoodDetail(_food);
      if (_disposed || requestId != _detailRequestId) return;
      _food = food;
    } catch (_) {
      if (!_disposed && requestId == _detailRequestId) rethrow;
    } finally {
      if (!_disposed && requestId == _detailRequestId) {
        _isLoadingDetail = false;
        notifyListeners();
      }
    }
  }

  /// 서버의 좋아요 목록을 기준으로 현재 음식 상태를 갱신
  ///
  /// 좋아요 상태 조회 실패는 상세 콘텐츠 이용을 막지 않으므로 오류를 노출하지
  /// 않고 기존 상태를 유지함
  Future<void> loadLikeStatus() async {
    _isLoadingLikeStatus = true;
    notifyListeners();
    try {
      final likedFoods = await _foodRepository.getLikedFoods();
      _isLiked = likedFoods.any((food) => food.id == _food.id);
    } catch (_) {
      // 보조 상태 조회 실패만으로 상세 화면 전체를 오류 상태로 만들지 않음
    } finally {
      _isLoadingLikeStatus = false;
      notifyListeners();
    }
  }

  /// 좋아요 상태를 낙관적으로 변경하고 실패하면 이전 상태로 복원
  ///
  /// 요청 중 추가 탭은 무시함 서버 요청이 실패하면 UI를 원래 값으로 되돌린
  /// 뒤 예외를 다시 전달해 화면이 사용자 메시지를 표시할 수 있게 함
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

  /// 먹방 영상 첫 페이지를 아직 조회하지 않은 경우 로드
  void loadMukbangVideos() {
    if (_hasLoadedMukbangVideos || _isLoadingMukbangVideos) return;
    _loadMukbangVideosPage(reset: true);
  }

  /// 조회 가능한 다음 먹방 영상 페이지를 로드
  void loadMoreMukbangVideos() {
    if (!_hasLoadedMukbangVideos ||
        !_hasMoreMukbangVideos ||
        _isLoadingMukbangVideos ||
        _isLoadingMoreMukbangVideos) {
      return;
    }
    _loadMukbangVideosPage(reset: false);
  }

  /// 먹방 영상 오류와 페이지 상태를 초기화한 뒤 다시 조회
  void retryMukbangVideos() {
    _hasLoadedMukbangVideos = false;
    _hasMoreMukbangVideos = true;
    _mukbangVideoPage = 0;
    _mukbangVideosError = null;
    notifyListeners();
    loadMukbangVideos();
  }

  /// 먹방 영상 정렬 기준을 [sortOption]으로 변경하고 첫 페이지부터 다시 조회.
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
      _mukbangVideosError = userErrorMessage(
        error,
        fallback: appL10n.videosLoadFailed,
      );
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
