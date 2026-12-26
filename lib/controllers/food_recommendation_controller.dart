import '../l10n/l10n.dart';

import 'package:flutter/foundation.dart';

import '../utils/user_error_message.dart';
import '../models/food_item.dart';
import '../models/food_recommendation_result.dart';
import '../models/recommendation_filter.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/personalized_food_recommendation_repository.dart';
import '../repositories/history_usage_consent_repository.dart';
import '../utils/idempotent_event_delivery_tracker.dart';

/// 추천 음식 목록의 조회, 이동, 선택 이벤트 전송 상태를 관리
class FoodRecommendationController extends ChangeNotifier {
  /// 음식과 인증 데이터를 제공할 저장소를 사용하는 추천 상태 생성
  FoodRecommendationController({
    required FoodRepository foodRepository,
    required AuthRepository authRepository,
  }) : _foodRepository = foodRepository,
       _authRepository = authRepository;

  static const _maxRecommendationCount = 10;
  static const _recentListCount = 3;

  final List<Set<String>> _recentFoodLists = [];

  final FoodRepository _foodRepository;
  final AuthRepository _authRepository;

  List<FoodItem> _foods = const [];
  int _currentIndex = 0;
  bool _isLoading = false;
  String? _errorMessage;
  int _requestId = 0;
  bool _disposed = false;
  String? _recommendationExposureId;
  bool _historyUsageConsented = false;
  final IdempotentEventDeliveryTracker<int> _selectionDeliveryTracker =
      IdempotentEventDeliveryTracker<int>();

  /// 현재 추천 음식 목록
  List<FoodItem> get foods => _foods;

  /// 화면에 표시 중인 추천 음식 위치
  int get currentIndex => _currentIndex;

  /// 추천 목록 조회 진행 여부
  bool get isLoading => _isLoading;

  /// 최근 추천 목록 조회 실패 메시지
  String? get errorMessage => _errorMessage;

  /// 표시할 추천 음식 존재 여부
  bool get hasFoods => _foods.isNotEmpty;

  /// 현재 위치의 추천 음식
  FoodItem get currentFood => _foods[_currentIndex];

  /// 현재 추천 응답의 노출 식별자
  String? get recommendationExposureId => _recommendationExposureId;

  /// 현재 정책에 대한 이력 활용 동의 여부
  bool get historyUsageConsented => _historyUsageConsented;

  /// 언어 변경 전의 음식 표현·노출 문맥과 진행 중인 조회를 무효화하는 작업
  ///
  /// 최근 추천 ID와 계정·필터 상태는 보존하며 호출자가 새 언어로 다시 조회
  void invalidateLanguage() {
    _requestId++;
    _foods = const [];
    _currentIndex = 0;
    _recommendationExposureId = null;
    _errorMessage = null;
    _selectionDeliveryTracker.clear();
    notifyListeners();
  }

  /// [isLoggedIn] 상태에 맞는 추천 목록을 조회하고 첫 음식으로 이동
  ///
  /// 로그인 회원은 서버 추천 조건과 개인화 API를 사용하고 게스트는 일반 추천을
  /// 사용함 이전 요청보다 늦게 완료된 응답은 요청 ID로 무시하며, 새 목록이
  /// 적용될 때 선택 이벤트의 멱등 전송 상태도 초기화함
  /// 최근 3개 목록은 제외하고, 후보가 없으면 오래된 목록부터 제외 해제
  /// 실패하거나 무시된 응답은 제외 기간에 반영하지 않으며 이력은 메모리에만 보관
  Future<void> load({required bool isLoggedIn}) async {
    final requestId = ++_requestId;
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();

    try {
      var skippedLists = 0;
      var result = await _loadRecommendations(
        isLoggedIn: isLoggedIn,
        excludedFoodIds: _excludedFoodIds(skippedLists),
      );
      while (result.foods.isEmpty && skippedLists < _recentFoodLists.length) {
        if (requestId != _requestId || _disposed) return;
        skippedLists += 1;
        result = await _loadRecommendations(
          isLoggedIn: isLoggedIn,
          excludedFoodIds: _excludedFoodIds(skippedLists),
        );
      }
      if (requestId != _requestId || _disposed) {
        // 새로 시작한 조회 결과를 오래된 응답이 덮어쓰지 않도록 무시
        return;
      }
      _foods = result.foods
          .take(_maxRecommendationCount)
          .toList(growable: false);
      _recommendationExposureId = result.exposureId;
      if (_foods.isNotEmpty) {
        _recentFoodLists.add(_foods.map((food) => food.id).toSet());
        if (_recentFoodLists.length > _recentListCount) {
          _recentFoodLists.removeAt(0);
        }
      }
      _selectionDeliveryTracker.clear();
      _currentIndex = 0;
      _isLoading = false;
      notifyListeners();
    } catch (error) {
      if (requestId != _requestId) {
        // 오래된 요청의 실패 메시지도 현재 화면 상태에 반영하지 않음
        return;
      }
      _errorMessage = userErrorMessage(
        error,
        fallback: appL10n.recommendationsLoadFailed,
      );
      _isLoading = false;
      notifyListeners();
    }
  }

  List<String> _excludedFoodIds(int skippedLists) => _recentFoodLists
      .skip(skippedLists)
      .expand((ids) => ids)
      .toSet()
      .toList(growable: false);

  /// 인증 상태와 회원이 명시적으로 저장한 추천 조건에 따라 조회 경로를 선택
  ///
  /// 추천 음식 리스트 설정은 검색 이력 기반 개인화 동의와 무관하게 항상 우선
  /// 적용. 이력 활용 동의는 서버의 개인화 점수 적용 및 이벤트 기록 여부만 결정.
  Future<FoodRecommendationResult> _loadRecommendations({
    required bool isLoggedIn,
    required List<String> excludedFoodIds,
  }) async {
    final consentRepository = _authRepository;
    if (!isLoggedIn) {
      _historyUsageConsented = false;
      return FoodRecommendationResult(
        foods: await _foodRepository.getRecommendedFoods(
          filter: RecommendationFilter(excludedFoodIds: excludedFoodIds),
        ),
      );
    }
    final preferences = await _authRepository.getRecommendationPreferences();
    final filter = RecommendationFilter(
      cuisineTypes: preferences.cuisineTypeCodes,
      categories: preferences.categoryCodes,
      excludedFoodIds: excludedFoodIds,
    );
    if (consentRepository is! HistoryUsageConsentRepository) {
      // 동의 확장 계약이 없는 테스트·대체 저장소는 기존 회원 추천 계약을 유지
      _historyUsageConsented = true;
      return _loadAuthenticatedRecommendations(filter: filter);
    }
    final historyUsageConsentRepository =
        consentRepository as HistoryUsageConsentRepository;
    final consent = await historyUsageConsentRepository
        .getHistoryUsageConsent();
    _historyUsageConsented = consent.consented;
    // 서버가 동의를 판정하되 회원이 직접 저장한 추천 조건은 항상 전달
    return _loadAuthenticatedRecommendations(filter: filter);
  }

  Future<FoodRecommendationResult> _loadAuthenticatedRecommendations({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    final repository = _foodRepository;
    if (repository is PersonalizedFoodRecommendationRepository) {
      // 로그인 회원의 Bearer 토큰과 선택적인 노출 ID를 받는 확장 저장소를 우선 사용
      final result =
          await (repository as PersonalizedFoodRecommendationRepository)
              .getPersonalizedRecommendedFoods(filter: filter);
      return result;
    }
    return FoodRecommendationResult(
      foods: await repository.getRecommendedFoods(filter: filter),
    );
  }

  /// 다음 추천 음식으로 이동.
  ///
  /// 이동할 음식이 있으면 `true`, 목록이 비었거나 마지막 음식이면 `false`를 반환.
  bool moveNext() {
    if (_foods.isEmpty || _currentIndex == _foods.length - 1) {
      return false;
    }
    _currentIndex += 1;
    notifyListeners();
    return true;
  }

  /// 이전 추천 음식으로 이동.
  ///
  /// 이동할 음식이 있으면 `true`, 목록이 비었거나 첫 음식이면 `false`를 반환.
  bool movePrevious() {
    if (_foods.isEmpty || _currentIndex == 0) {
      return false;
    }
    _currentIndex -= 1;
    notifyListeners();
    return true;
  }

  /// 현재 추천 음식 선택을 노출 ID 및 결과 위치와 함께 저장.
  ///
  /// 개인화 노출 ID가 없거나 저장소가 선택 이벤트 API를 지원하지 않으면
  /// 아무 작업도 하지 않음 같은 위치의 중복 탭과 동시 전송은 추적기가
  /// 차단하고 실패 재시도에는 동일한 이벤트 ID를 사용. 저장 시도가 끝나면
  /// 완료되며 전송 오류는 호출자에게 전달.
  Future<void> recordCurrentRecommendationSelection() async {
    final exposureId = _recommendationExposureId;
    final repository = _foodRepository;
    final position = _currentIndex;
    if (exposureId == null ||
        repository is! PersonalizedFoodRecommendationRepository) {
      // 일반 추천과 테스트 저장소에는 서버가 연결할 추천 노출이 없음
      return;
    }
    await _selectionDeliveryTracker.deliver(
      position,
      (eventId) => (repository as PersonalizedFoodRecommendationRepository)
          .recordRecommendationSelection(
            exposureId: exposureId,
            eventId: eventId,
            foodId: currentFood.id,
            position: position,
          ),
    );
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
