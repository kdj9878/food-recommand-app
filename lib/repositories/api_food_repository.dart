import '../l10n/l10n.dart';
import '../services/app_language_controller.dart';

import 'dart:convert';
import 'dart:io';

import '../config/api_config.dart';
import '../config/api_constants.dart';
import '../models/ai_recipe.dart';
import '../models/food_item.dart';
import '../models/food_recommendation_result.dart';
import '../models/food_search_filter.dart';
import '../models/food_search_options.dart';
import '../models/food_search_record.dart';
import '../models/mukbang_video.dart';
import '../models/recommendation_filter.dart';
import '../models/recommendation_option.dart';
import '../models/recommendation_preferences.dart';
import '../models/sort_option.dart';
import '../services/pending_behavior_event_queue.dart';
import 'api_response_parser.dart';
import 'api_client.dart';
import 'auth_session_store.dart';
import 'authenticated_request_executor.dart';
import 'food_repository.dart';
import 'food_search_history_repository.dart';
import 'personalized_food_recommendation_repository.dart';

/// 백엔드 추천 음식 API에서 음식 데이터를 가져오는 저장소.
class ApiFoodRepository
    implements
        FoodRepository,
        FoodSearchHistoryRepository,
        PersonalizedFoodRecommendationRepository {
  /// 추천 음식 API 저장소를 생성
  ApiFoodRepository({
    ApiConfig apiConfig = const ApiConfig(),
    AuthSessionStore? sessionStore,
    AuthenticatedRequestExecutor? authenticatedRequestExecutor,
    ApiClient? apiClient,
    PendingBehaviorEventQueue? pendingBehaviorEventQueue,
  }) : _apiConfig = apiConfig,
       _sessionStore = sessionStore ?? MemoryAuthSessionStore(),
       _authenticatedRequestExecutor = authenticatedRequestExecutor,
       _apiClient = apiClient ?? const IoApiClient(),
       _pendingBehaviorEventQueue =
           pendingBehaviorEventQueue ?? PendingBehaviorEventQueue();

  final ApiConfig _apiConfig;
  final AuthSessionStore _sessionStore;
  final ApiClient _apiClient;
  final PendingBehaviorEventQueue _pendingBehaviorEventQueue;
  AuthenticatedRequestExecutor? _authenticatedRequestExecutor;

  AuthenticatedRequestExecutor get _executor =>
      _authenticatedRequestExecutor ??= AuthenticatedRequestExecutor(
        apiConfig: _apiConfig,
        sessionStore: _sessionStore,
        apiClient: _apiClient,
      );

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/recommendations',
    ).replace(queryParameters: _recommendationQueryParameters(filter));
    final decoded = await _getJsonList(
      uri,
      requestFailureMessage: appL10n.recommendationsLoadFailed,
      connectionFailureMessage: appL10n.recommendationsConnectionFailed,
      timeoutMessage: appL10n.recommendationsLoadFailed,
      formatFailureMessage: appL10n.recommendationsLoadFailed,
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_foodFromJson)
        .toList();
  }

  @override
  Future<FoodRecommendationResult> getPersonalizedRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/recommendations',
    ).replace(queryParameters: _recommendationQueryParameters(filter));
    return _authorized(
      () => _executor.execute((accessToken) async {
        final response = await _sendAuthenticatedJsonList(
          uri,
          accessToken: accessToken,
        );
        return FoodRecommendationResult(
          foods: response.values
              .whereType<Map<String, Object?>>()
              .map(_foodFromJson)
              .toList(),
          exposureId: response.exposureId,
        );
      }),
    );
  }

  Future<_PersonalizedRecommendationResponse> _sendAuthenticatedJsonList(
    Uri uri, {
    required String accessToken,
  }) async {
    try {
      final response = await _apiClient.send(
        ApiRequest(
          method: ApiHttpMethod.get,
          uri: uri,
          accessToken: accessToken,
        ),
      );
      if (response.statusCode == HttpStatus.unauthorized) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        throw FoodApiException(appL10n.recommendationsLoadFailed);
      }
      final decoded = jsonDecode(response.body);
      if (decoded is! List) {
        throw FoodApiException(appL10n.recommendationsLoadFailed);
      }
      return _PersonalizedRecommendationResponse(
        values: decoded,
        exposureId: response.header('x-recommendation-exposure-id'),
      );
    } on ApiConnectionException {
      throw FoodApiException(appL10n.recommendationsConnectionFailed);
    } on ApiTimeoutException {
      throw FoodApiException(appL10n.recommendationsLoadFailed);
    } on FormatException {
      throw FoodApiException(appL10n.recommendationsLoadFailed);
    }
  }

  @override
  Future<void> recordRecommendationSelection({
    required String exposureId,
    required String eventId,
    required String foodId,
    required int position,
  }) => _recordPendingBehaviorEvent(
    PendingBehaviorEvent(
      type: PendingBehaviorEventType.recommendationSelection,
      contextId: exposureId,
      eventId: eventId,
      foodId: foodId,
      position: position,
      createdAt: DateTime.now().toUtc(),
    ),
  );

  Future<void> _sendRecommendationSelection(PendingBehaviorEvent event) {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/me/food-searches/recommendation-exposures/'
      '${Uri.encodeComponent(event.contextId)}/selections',
    );
    return _authorized(
      () => _executor.execute(
        (accessToken) => _sendJsonMap(
          ApiHttpMethod.post,
          uri,
          accessToken: accessToken,
          jsonBody: {
            'eventId': event.eventId,
            'foodId': int.parse(event.foodId),
            'position': event.position,
          },
          requestFailureMessage: appL10n.recommendationSelectionFailed,
          connectionFailureMessage: appL10n.recommendationSelectionFailed,
          timeoutMessage: appL10n.recommendationSelectionFailed,
          formatFailureMessage: appL10n.recommendationSelectionFailed,
        ),
      ),
    );
  }

  Map<String, Object> _recommendationQueryParameters(
    RecommendationFilter filter,
  ) {
    final queryParameters = <String, Object>{'limit': '10'};
    if (filter.excludedFoodIds.isNotEmpty) {
      queryParameters['excludedFoodIds'] = filter.excludedFoodIds;
    }
    if (filter.cuisineTypes.isNotEmpty) {
      queryParameters['cuisineTypeCodes'] = filter.cuisineTypes;
    }
    if (filter.categories.isNotEmpty) {
      queryParameters['categoryCodes'] = filter.categories;
    }
    return queryParameters;
  }

  @override
  Future<RecommendationPreferences> getRecommendationPreferences() async {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/recommendation-options',
    );
    final decoded = await _getJsonMap(
      uri,
      requestFailureMessage: appL10n.preferencesLoadFailed,
      connectionFailureMessage: appL10n.preferencesLoadFailed,
      timeoutMessage: appL10n.preferencesLoadFailed,
      formatFailureMessage: appL10n.preferencesLoadFailed,
    );

    return RecommendationPreferences(
      cuisineTypes: _recommendationOptionsFromJson(decoded, 'cuisineTypes'),
      categories: _recommendationOptionsFromJson(decoded, 'categories'),
    );
  }

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) async {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/search',
    ).replace(queryParameters: _searchQueryParameters(filter));
    final decoded = await _getJsonList(
      uri,
      requestFailureMessage: appL10n.searchResultsFailed,
      connectionFailureMessage: appL10n.searchResultsFailed,
      timeoutMessage: appL10n.searchResultsFailed,
      formatFailureMessage: appL10n.searchResultsFailed,
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_foodFromJson)
        .toList();
  }

  @override
  Future<int> countFoods(FoodSearchFilter filter) async {
    final message = appL10n.searchCountFailed;
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/search/count',
    ).replace(queryParameters: _searchQueryParameters(filter));
    final decoded = await _getJsonMap(
      uri,
      requestFailureMessage: message,
      connectionFailureMessage: message,
      timeoutMessage: message,
      formatFailureMessage: message,
    );
    final count = decoded['count'];
    if (count is! int || count < 0) {
      throw FoodApiException(message);
    }
    return count;
  }

  @override
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  }) {
    final uri = Uri.parse('${_apiConfig.baseUrl}/api/me/food-searches');
    return _authorized(
      () => _executor.execute((accessToken) async {
        final decoded = await _sendJsonMap(
          ApiHttpMethod.post,
          uri,
          accessToken: accessToken,
          jsonBody: {
            'query': filter.query.trim(),
            'cuisineTypeCodes': filter.cuisineTypeCodes,
            'categoryCodes': filter.categoryCodes,
            'tagCodes': filter.tagCodes,
            'resultCount': resultCount,
          },
          requestFailureMessage: appL10n.searchHistoryFailed,
          connectionFailureMessage: appL10n.searchHistoryFailed,
          timeoutMessage: appL10n.searchHistoryFailed,
          formatFailureMessage: appL10n.searchHistoryFailed,
        );
        final searchSessionId = decoded['searchSessionId'];
        final duplicate = decoded['duplicate'];
        final searchedAt = decoded['searchedAt'];
        final recorded = decoded['recorded'] ?? true;
        if (duplicate is! bool || recorded is! bool) {
          throw FoodApiException(appL10n.searchHistoryFailed);
        }
        if (recorded && (searchSessionId is! String || searchedAt is! String)) {
          throw FoodApiException(appL10n.searchHistoryFailed);
        }
        return FoodSearchRecord(
          searchSessionId: searchSessionId is String ? searchSessionId : null,
          duplicate: duplicate,
          searchedAt: searchedAt is String ? DateTime.parse(searchedAt) : null,
          recorded: recorded,
        );
      }),
    );
  }

  @override
  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  }) => _recordPendingBehaviorEvent(
    PendingBehaviorEvent(
      type: PendingBehaviorEventType.foodSearchSelection,
      contextId: searchSessionId,
      eventId: eventId,
      foodId: foodId,
      position: position,
      createdAt: DateTime.now().toUtc(),
    ),
  );

  Future<void> _sendFoodSelection(PendingBehaviorEvent event) {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/me/food-searches/'
      '${Uri.encodeComponent(event.contextId)}/selections',
    );
    return _authorized(
      () => _executor.execute(
        (accessToken) => _sendJsonMap(
          ApiHttpMethod.post,
          uri,
          accessToken: accessToken,
          jsonBody: {
            'eventId': event.eventId,
            'foodId': int.parse(event.foodId),
            'position': event.position,
          },
          requestFailureMessage: appL10n.searchSelectionFailed,
          connectionFailureMessage: appL10n.searchHistoryFailed,
          timeoutMessage: appL10n.searchHistoryFailed,
          formatFailureMessage: appL10n.searchSelectionFailed,
        ),
      ),
    );
  }

  /// 선택 행동을 로컬에 먼저 보관한 뒤 서버로 전송
  ///
  /// 성공하면 큐에서 제거함 실패하면 횟수를 기록하고 원래 예외를 다시
  /// 전달하므로 화면 흐름과 다음 앱 시작 시 재전송을 동시에 지원함
  Future<void> _recordPendingBehaviorEvent(PendingBehaviorEvent event) async {
    // 요청 도중 앱이 종료돼도 동일한 멱등 ID로 재전송할 수 있도록 선저장
    await _pendingBehaviorEventQueue.enqueue(event);
    try {
      await _sendPendingBehaviorEvent(event);
      await _pendingBehaviorEventQueue.remove(event.eventId);
    } on Object {
      await _pendingBehaviorEventQueue.recordFailure(event.eventId);
      rethrow;
    }
  }

  /// 보관 중인 이벤트를 최초 생성한 멱등 ID로 순차 재전송
  ///
  /// 개별 실패는 뒤 이벤트 전송을 막지 않음 성공 이벤트는 즉시 제거하고
  /// 실패 이벤트는 실패 횟수만 증가시켜 다음 복구 시도 대상으로 남김
  Future<void> flushPendingBehaviorEvents() async {
    final events = await _pendingBehaviorEventQueue.pendingEvents();
    for (final event in events) {
      try {
        await _sendPendingBehaviorEvent(event);
        await _pendingBehaviorEventQueue.remove(event.eventId);
      } on Object {
        // 하나의 영구 오류나 일시 장애가 나머지 이벤트 처리를 막지 않음
        await _pendingBehaviorEventQueue.recordFailure(event.eventId);
      }
    }
  }

  /// 로그아웃이나 회원 탈퇴 후 보관 중인 회원 행동 이벤트를 제거
  Future<void> clearPendingBehaviorEvents() =>
      _pendingBehaviorEventQueue.clear();

  Future<void> _sendPendingBehaviorEvent(PendingBehaviorEvent event) =>
      switch (event.type) {
        PendingBehaviorEventType.foodSearchSelection => _sendFoodSelection(
          event,
        ),
        PendingBehaviorEventType.recommendationSelection =>
          _sendRecommendationSelection(event),
      };

  Map<String, Object> _searchQueryParameters(FoodSearchFilter filter) {
    final queryParameters = <String, Object>{};
    if (filter.query.trim().isNotEmpty) {
      queryParameters['query'] = filter.query.trim();
    }
    if (filter.cuisineTypeCodes.isNotEmpty) {
      queryParameters['cuisineTypeCodes'] = filter.cuisineTypeCodes;
    }
    if (filter.categoryCodes.isNotEmpty) {
      queryParameters['categoryCodes'] = filter.categoryCodes;
    }
    if (filter.tagCodes.isNotEmpty) {
      queryParameters['tagCodes'] = filter.tagCodes;
    }
    return queryParameters;
  }

  @override
  Future<FoodSearchOptions> getFoodSearchOptions() async {
    final uri = Uri.parse('${_apiConfig.baseUrl}/api/foods/search-options');
    final decoded = await _getJsonMap(
      uri,
      requestFailureMessage: appL10n.searchOptionsFailed,
      connectionFailureMessage: appL10n.searchOptionsFailed,
      timeoutMessage: appL10n.searchOptionsFailed,
      formatFailureMessage: appL10n.searchOptionsFailed,
    );

    return FoodSearchOptions(
      cuisineTypes: _recommendationOptionsFromJson(decoded, 'cuisineTypes'),
      categories: _recommendationOptionsFromJson(decoded, 'categories'),
      tags: _recommendationOptionsFromJson(decoded, 'tags'),
    );
  }

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/${Uri.encodeComponent(food.id)}',
    );
    final decoded = await _getJsonMap(
      uri,
      requestFailureMessage: appL10n.foodDetailFailed,
      connectionFailureMessage: appL10n.foodDetailFailed,
      timeoutMessage: appL10n.foodDetailFailed,
      formatFailureMessage: appL10n.foodDetailFailed,
    );

    return _foodFromJson(decoded);
  }

  @override
  Future<List<FoodItem>> getLikedFoods() async {
    final uri = _likedFoodsUri();
    final decoded = await _authorized(
      () async => _executor.execute(
        (accessToken) => _getJsonList(
          uri,
          accessToken: accessToken,
          requestFailureMessage: appL10n.likedFoodsFailed,
          connectionFailureMessage: appL10n.likedFoodsFailed,
          timeoutMessage: appL10n.likedFoodsFailed,
          formatFailureMessage: appL10n.likedFoodsFailed,
        ),
      ),
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_foodFromJson)
        .toList();
  }

  @override
  Future<void> addLikedFood(FoodItem food) {
    return _authorized(
      () => _executor.execute(
        (accessToken) => _sendEmptyRequest(
          ApiHttpMethod.post,
          _likedFoodUri(food),
          accessToken: accessToken,
          requestFailureMessage: appL10n.likeSaveFailed,
          connectionFailureMessage: appL10n.likeSaveFailed,
          timeoutMessage: appL10n.likeSaveFailed,
        ),
      ),
    );
  }

  @override
  Future<void> removeLikedFood(FoodItem food) {
    return _authorized(
      () => _executor.execute(
        (accessToken) => _sendEmptyRequest(
          ApiHttpMethod.delete,
          _likedFoodUri(food),
          accessToken: accessToken,
          requestFailureMessage: appL10n.likeRemoveFailed,
          connectionFailureMessage: appL10n.likeRemoveFailed,
          timeoutMessage: appL10n.likeRemoveFailed,
        ),
      ),
    );
  }

  @override
  Future<List<MukbangVideo>> getMukbangVideos(
    FoodItem food, {
    SortOption sortOption = SortOption.latest,
    int page = 0,
    int size = 10,
  }) async {
    final uri =
        Uri.parse(
          '${_apiConfig.baseUrl}/api/foods/${Uri.encodeComponent(food.id)}/mukbang-videos',
        ).replace(
          queryParameters: {
            'sort': sortOption.name,
            'page': '$page',
            'size': '$size',
          },
        );
    final decoded = await _getJsonList(
      uri,
      requestFailureMessage: appL10n.videosLoadFailed,
      connectionFailureMessage: appL10n.videosLoadFailed,
      timeoutMessage: appL10n.videosLoadFailed,
      formatFailureMessage: appL10n.videosLoadFailed,
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_mukbangVideoFromJson)
        .toList();
  }

  Future<List<Object?>> _getJsonList(
    Uri uri, {
    String? accessToken,
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
    required String formatFailureMessage,
  }) => _getJson(
    uri,
    accessToken: accessToken,
    requestFailureMessage: requestFailureMessage,
    connectionFailureMessage: connectionFailureMessage,
    timeoutMessage: timeoutMessage,
    formatFailureMessage: formatFailureMessage,
    parse: (decoded) {
      if (decoded is! List) {
        throw FoodApiException(formatFailureMessage);
      }
      return decoded;
    },
  );

  Future<Map<String, Object?>> _getJsonMap(
    Uri uri, {
    String? accessToken,
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
    required String formatFailureMessage,
  }) => _getJson(
    uri,
    accessToken: accessToken,
    requestFailureMessage: requestFailureMessage,
    connectionFailureMessage: connectionFailureMessage,
    timeoutMessage: timeoutMessage,
    formatFailureMessage: formatFailureMessage,
    parse: (decoded) {
      if (decoded is! Map<String, Object?>) {
        throw FoodApiException(formatFailureMessage);
      }
      return decoded;
    },
  );

  Future<T> _getJson<T>(
    Uri uri, {
    String? accessToken,
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
    required String formatFailureMessage,
    required T Function(Object? decoded) parse,
  }) async {
    try {
      final response = await _apiClient.send(
        ApiRequest(
          method: ApiHttpMethod.get,
          uri: uri,
          accessToken: accessToken,
        ),
      );
      if (response.statusCode == HttpStatus.unauthorized &&
          accessToken != null) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        throw FoodApiException(requestFailureMessage);
      }

      return parse(jsonDecode(response.body));
    } on ApiConnectionException {
      throw FoodApiException(connectionFailureMessage);
    } on ApiTimeoutException {
      throw FoodApiException(timeoutMessage);
    } on FormatException {
      throw FoodApiException(formatFailureMessage);
    } on ApiResponseFormatException catch (error) {
      throw FoodApiException(error.message);
    }
  }

  Future<void> _sendEmptyRequest(
    ApiHttpMethod method,
    Uri uri, {
    required String accessToken,
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
  }) async {
    final generation = AppLanguageController.instance.generation;
    String currentMessage(String message) =>
        generation == AppLanguageController.instance.generation
        ? message
        : appL10n.requestFailed;
    try {
      final response = await _apiClient.send(
        ApiRequest(method: method, uri: uri, accessToken: accessToken),
      );
      if (response.statusCode == HttpStatus.unauthorized) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        throw FoodApiException(currentMessage(requestFailureMessage));
      }
    } on ApiConnectionException {
      throw FoodApiException(currentMessage(connectionFailureMessage));
    } on ApiTimeoutException {
      throw FoodApiException(currentMessage(timeoutMessage));
    }
  }

  Future<Map<String, Object?>> _sendJsonMap(
    ApiHttpMethod method,
    Uri uri, {
    required String accessToken,
    required Map<String, Object?> jsonBody,
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
    required String formatFailureMessage,
  }) async {
    try {
      final response = await _apiClient.send(
        ApiRequest(
          method: method,
          uri: uri,
          accessToken: accessToken,
          jsonBody: jsonBody,
        ),
      );
      if (response.statusCode == HttpStatus.unauthorized) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        throw FoodApiException(requestFailureMessage);
      }
      final decoded = jsonDecode(response.body);
      if (decoded is! Map<String, Object?>) {
        throw FoodApiException(formatFailureMessage);
      }
      return decoded;
    } on ApiConnectionException {
      throw FoodApiException(connectionFailureMessage);
    } on ApiTimeoutException {
      throw FoodApiException(timeoutMessage);
    } on FormatException {
      throw FoodApiException(formatFailureMessage);
    }
  }

  FoodItem _foodFromJson(Map<String, Object?> json) {
    final id = _requiredIdString(json, 'id');
    final name = _requiredString(json, 'name');
    final cuisineType = _requiredString(json, 'cuisineType');
    final category = ApiResponseParser.optionalString(json, 'category') ?? '';
    final shortDescription =
        ApiResponseParser.optionalString(json, 'shortDescription') ??
        _requiredString(json, 'short_description');
    final description =
        ApiResponseParser.optionalString(json, 'description') ??
        shortDescription;
    final imageUrl = _resolveBackendUrl(_requiredString(json, 'imageUrl'));
    return FoodItem(
      id: id,
      name: name,
      cuisineType: cuisineType,
      category: category,
      shortDescription: shortDescription,
      description: description,
      imageUrl: imageUrl,
      tags: _optionalStringList(json, 'tags'),
      videos: _optionalMukbangVideos(json),
      aiRecipe: _optionalAiRecipe(json),
    );
  }

  AiRecipe? _optionalAiRecipe(Map<String, Object?> json) {
    final value = json['aiRecipe'];
    if (value == null) {
      return null;
    }
    if (value is! Map<String, Object?>) {
      throw const FormatException('Invalid ai recipe payload.');
    }
    return AiRecipe(
      summary: _requiredString(value, 'summary'),
      serving: _requiredString(value, 'serving'),
      cookingTimeMinutes: _requiredInt(value, 'cookingTimeMinutes'),
      difficulty: _requiredString(value, 'difficulty'),
      sourceType: _requiredString(value, 'sourceType'),
      ingredients: _requiredAiRecipeIngredients(value),
      steps: _optionalStringList(value, 'steps'),
    );
  }

  List<AiRecipeIngredient> _requiredAiRecipeIngredients(
    Map<String, Object?> json,
  ) {
    final value = json['ingredients'];
    if (value is! List) {
      throw const FormatException('Invalid ai recipe ingredients payload.');
    }
    return value
        .whereType<Map<String, Object?>>()
        .map(
          (ingredient) => AiRecipeIngredient(
            name: _requiredString(ingredient, 'name'),
            amount: _requiredString(ingredient, 'amount'),
          ),
        )
        .toList(growable: false);
  }

  List<String> _optionalStringList(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value == null) {
      return const [];
    }
    if (value is! List) {
      throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
    }
    return value.map((item) {
      if (item is! String) {
        throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
      }
      return item;
    }).toList();
  }

  List<MukbangVideo> _optionalMukbangVideos(Map<String, Object?> json) {
    final value = json['videos'];
    if (value == null) {
      return const [];
    }
    if (value is! List) {
      throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
    }
    return value.map((item) {
      if (item is! Map<String, Object?>) {
        throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
      }
      return _mukbangVideoFromJson(item);
    }).toList();
  }

  MukbangVideo _mukbangVideoFromJson(Map<String, Object?> json) {
    return MukbangVideo(
      title: _requiredMukbangVideoString(json, 'title'),
      creator: _requiredMukbangVideoString(json, 'creator'),
      uploadedAgo: _requiredMukbangVideoString(json, 'uploadedAgo'),
      likes: _requiredMukbangVideoString(json, 'likes'),
      views: _requiredMukbangVideoString(json, 'views'),
      thumbnailUrl: _requiredMukbangVideoString(json, 'thumbnailUrl'),
      videoUrl: _requiredMukbangVideoString(json, 'videoUrl'),
    );
  }

  List<RecommendationOption> _recommendationOptionsFromJson(
    Map<String, Object?> json,
    String key,
  ) {
    final value = json[key];
    if (value is! List) {
      throw FoodApiException(appL10n.preferencesLoadFailed);
    }
    return value.map((item) {
      if (item is! Map<String, Object?>) {
        throw FoodApiException(appL10n.preferencesLoadFailed);
      }
      final code = item['code'];
      final name = item['name'];
      if (code is! String || name is! String) {
        throw FoodApiException(appL10n.preferencesLoadFailed);
      }
      return RecommendationOption(code: code, name: name);
    }).toList();
  }

  String _requiredString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: appL10n.recommendationsLoadFailed,
    );
  }

  String _requiredIdString(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is String && value.isNotEmpty) {
      return value;
    }
    if (value is num) {
      return value.toString();
    }
    throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
  }

  int _requiredInt(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is int) {
      return value;
    }
    if (value is num) {
      return value.toInt();
    }
    throw ApiResponseFormatException(appL10n.recommendationsLoadFailed);
  }

  String _requiredMukbangVideoString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: appL10n.videosLoadFailed,
    );
  }

  String _resolveBackendUrl(String value) {
    final uri = Uri.tryParse(value);
    if (uri != null && uri.hasScheme) {
      return value;
    }
    final baseUri = Uri.parse(_apiConfig.baseUrl);
    return baseUri.resolve(value).toString();
  }

  Uri _likedFoodsUri() {
    return Uri.parse('${_apiConfig.baseUrl}/api/me/liked-foods');
  }

  Uri _likedFoodUri(FoodItem food) {
    return Uri.parse(
      '${_apiConfig.baseUrl}/api/me/liked-foods/${Uri.encodeComponent(food.id)}',
    );
  }

  Future<T> _authorized<T>(Future<T> Function() request) async {
    try {
      return await request();
    } on SessionRefreshException {
      throw FoodApiException(appL10n.loginRequiredAgain);
    }
  }
}

class _PersonalizedRecommendationResponse {
  const _PersonalizedRecommendationResponse({
    required this.values,
    required this.exposureId,
  });

  final List<Object?> values;
  final String? exposureId;
}
