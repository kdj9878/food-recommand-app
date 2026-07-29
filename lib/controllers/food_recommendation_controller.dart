import 'package:flutter/foundation.dart';

import '../models/food_item.dart';
import '../models/food_recommendation_result.dart';
import '../models/recommendation_filter.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/personalized_food_recommendation_repository.dart';
import '../utils/event_id_generator.dart';

class FoodRecommendationController extends ChangeNotifier {
  FoodRecommendationController({
    required FoodRepository foodRepository,
    required AuthRepository authRepository,
  }) : _foodRepository = foodRepository,
       _authRepository = authRepository;

  static const _maxRecommendationCount = 10;

  final FoodRepository _foodRepository;
  final AuthRepository _authRepository;

  List<FoodItem> _foods = const [];
  int _currentIndex = 0;
  bool _isLoading = false;
  String? _errorMessage;
  int _requestId = 0;
  bool _disposed = false;
  String? _recommendationExposureId;
  final Set<int> _recordedSelectionPositions = {};

  List<FoodItem> get foods => _foods;
  int get currentIndex => _currentIndex;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;
  bool get hasFoods => _foods.isNotEmpty;
  FoodItem get currentFood => _foods[_currentIndex];
  String? get recommendationExposureId => _recommendationExposureId;

  Future<void> load({required bool isLoggedIn}) async {
    final requestId = ++_requestId;
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();

    try {
      final result = isLoggedIn
          ? await _loadMemberRecommendations()
          : FoodRecommendationResult(
              foods: await _foodRepository.getRecommendedFoods(),
            );
      if (requestId != _requestId) {
        return;
      }
      _foods = result.foods
          .take(_maxRecommendationCount)
          .toList(growable: false);
      _recommendationExposureId = result.exposureId;
      _recordedSelectionPositions.clear();
      _currentIndex = 0;
      _isLoading = false;
      notifyListeners();
    } catch (error) {
      if (requestId != _requestId) {
        return;
      }
      _errorMessage = error.toString();
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<FoodRecommendationResult> _loadMemberRecommendations() async {
    final preferences = await _authRepository.getRecommendationPreferences();
    final filter = RecommendationFilter(
      cuisineTypes: preferences.cuisineTypeCodes,
      categories: preferences.categoryCodes,
    );
    final repository = _foodRepository;
    if (repository is PersonalizedFoodRecommendationRepository) {
      final result =
          await (repository as PersonalizedFoodRecommendationRepository)
              .getPersonalizedRecommendedFoods(filter: filter);
      return result;
    }
    return FoodRecommendationResult(
      foods: await repository.getRecommendedFoods(filter: filter),
    );
  }

  bool moveNext() {
    if (_foods.isEmpty || _currentIndex == _foods.length - 1) {
      return false;
    }
    _currentIndex += 1;
    notifyListeners();
    return true;
  }

  bool movePrevious() {
    if (_foods.isEmpty || _currentIndex == 0) {
      return false;
    }
    _currentIndex -= 1;
    notifyListeners();
    return true;
  }

  Future<void> recordCurrentRecommendationSelection() async {
    final exposureId = _recommendationExposureId;
    final repository = _foodRepository;
    final position = _currentIndex;
    if (exposureId == null ||
        repository is! PersonalizedFoodRecommendationRepository ||
        !_recordedSelectionPositions.add(position)) {
      return;
    }
    try {
      await (repository as PersonalizedFoodRecommendationRepository)
          .recordRecommendationSelection(
            exposureId: exposureId,
            eventId: generateEventId(),
            foodId: currentFood.id,
            position: position,
          );
    } catch (_) {
      _recordedSelectionPositions.remove(position);
      rethrow;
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
