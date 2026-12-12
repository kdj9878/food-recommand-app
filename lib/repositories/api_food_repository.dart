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
      requestFailureMessage: '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage:
          '음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
        throw const FoodApiException('음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
      }
      final decoded = jsonDecode(response.body);
      if (decoded is! List) {
        throw const FoodApiException('음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
      }
      return _PersonalizedRecommendationResponse(
        values: decoded,
        exposureId: response.header('x-recommendation-exposure-id'),
      );
    } on ApiConnectionException {
      throw const FoodApiException(
        '음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.',
      );
    } on ApiTimeoutException {
      throw const FoodApiException('음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
    } on FormatException {
      throw const FoodApiException('음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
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
          requestFailureMessage: '추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          formatFailureMessage: '추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      requestFailureMessage: '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage: '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      requestFailureMessage: '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage: '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_foodFromJson)
        .toList();
  }

  @override
  Future<int> countFoods(FoodSearchFilter filter) async {
    const message = '조회 대상 건수를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';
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
      throw const FoodApiException(message);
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
          requestFailureMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          formatFailureMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
        );
        final searchSessionId = decoded['searchSessionId'];
        final duplicate = decoded['duplicate'];
        final searchedAt = decoded['searchedAt'];
        final recorded = decoded['recorded'] ?? true;
        if (duplicate is! bool || recorded is! bool) {
          throw const FoodApiException('검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.');
        }
        if (recorded && (searchSessionId is! String || searchedAt is! String)) {
          throw const FoodApiException('검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.');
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
          requestFailureMessage: '검색 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          formatFailureMessage: '검색 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      requestFailureMessage: '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage: '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      requestFailureMessage: '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage: '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
          requestFailureMessage: '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
          formatFailureMessage: '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
          requestFailureMessage: '좋아요를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '좋아요를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '좋아요를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.',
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
          requestFailureMessage: '좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.',
          connectionFailureMessage: '좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.',
          timeoutMessage: '좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      requestFailureMessage: '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      connectionFailureMessage: '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      timeoutMessage: '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      formatFailureMessage: '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
    try {
      final response = await _apiClient.send(
        ApiRequest(method: method, uri: uri, accessToken: accessToken),
      );
      if (response.statusCode == HttpStatus.unauthorized) {
        throw const UnauthorizedRequestException();
      }
      if (!response.isSuccessful) {
        throw FoodApiException(requestFailureMessage);
      }
    } on ApiConnectionException {
      throw FoodApiException(connectionFailureMessage);
    } on ApiTimeoutException {
      throw FoodApiException(timeoutMessage);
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
      throw const ApiResponseFormatException(
        '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      );
    }
    return value.map((item) {
      if (item is! String) {
        throw const ApiResponseFormatException(
          '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        );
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
      throw const ApiResponseFormatException(
        '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
      );
    }
    return value.map((item) {
      if (item is! Map<String, Object?>) {
        throw const ApiResponseFormatException(
          '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        );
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
      throw const FoodApiException('추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
    }
    return value.map((item) {
      if (item is! Map<String, Object?>) {
        throw const FoodApiException('추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
      }
      final code = item['code'];
      final name = item['name'];
      if (code is! String || name is! String) {
        throw const FoodApiException('추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
      }
      return RecommendationOption(code: code, name: name);
    }).toList();
  }

  String _requiredString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
    throw const ApiResponseFormatException(
      '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
    );
  }

  int _requiredInt(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is int) {
      return value;
    }
    if (value is num) {
      return value.toInt();
    }
    throw const ApiResponseFormatException(
      '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
    );
  }

  String _requiredMukbangVideoString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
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
      throw const FoodApiException('다시 로그인이 필요해요. 로그인 후 이용해 주세요.');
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
