import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/api_food_repository.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/services/pending_behavior_event_queue.dart';

void main() {
  test('검색 건수는 전체 건수를 파싱하고 모든 조건을 전달', () async {
    final client = _FakeApiClient(
      const ApiResponse(statusCode: 200, body: '{"count":42}'),
    );
    final repository = ApiFoodRepository(apiClient: client);
    expect(
      await repository.countFoods(
        const FoodSearchFilter(
          query: ' 라멘 ',
          cuisineTypeCodes: ['JP', 'KR'],
          categoryCodes: ['NOODLE'],
          tagCodes: ['SPICY', 'HOT'],
        ),
      ),
      42,
    );
    expect(client.lastRequest?.uri.path, '/api/foods/search/count');
    expect(client.lastRequest?.uri.queryParametersAll, {
      'query': ['라멘'],
      'cuisineTypeCodes': ['JP', 'KR'],
      'categoryCodes': ['NOODLE'],
      'tagCodes': ['SPICY', 'HOT'],
    });
  });
  for (final body in [
    '{"count":0}',
    '{"count":-1}',
    '{"count":1.5}',
    '{"count":"4"}',
    '{}',
  ]) {
    test('검색 건수 응답 검증: $body', () async {
      final repository = ApiFoodRepository(
        apiClient: _FakeApiClient(ApiResponse(statusCode: 200, body: body)),
      );
      if (body == '{"count":0}') {
        expect(await repository.countFoods(const FoodSearchFilter()), 0);
      } else {
        await expectLater(
          repository.countFoods(const FoodSearchFilter()),
          throwsA(isA<FoodApiException>()),
        );
      }
    });
  }
  test('검색 태그 분류 필드가 추가되어도 기존 코드와 이름을 파싱', () async {
    final client = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body:
            '{"cuisineTypes":[],"categories":[],"tags":'
            '[{"code":"PORK","name":"돼지고기","groupCode":"INGREDIENT"}]}',
      ),
    );
    final repository = ApiFoodRepository(apiClient: client);

    final options = await repository.getFoodSearchOptions();

    expect(options.tags.single.code, 'PORK');
    expect(options.tags.single.name, '돼지고기');
    expect(client.lastRequest?.uri.path, '/api/foods/search-options');
  });
  for (final personalized in [false, true]) {
    test('추천 제외 음식 ID를 반복 파라미터로 전달: 개인화=$personalized', () async {
      final client = _FakeApiClient(
        const ApiResponse(statusCode: 200, body: '[]'),
      );
      final repository = ApiFoodRepository(
        apiClient: client,
        sessionStore: MemoryAuthSessionStore()..saveAccessToken('access-token'),
      );
      const filter = RecommendationFilter(excludedFoodIds: ['1', '2']);
      if (personalized) {
        await repository.getPersonalizedRecommendedFoods(filter: filter);
      } else {
        await repository.getRecommendedFoods(filter: filter);
      }
      expect(client.lastRequest?.uri.queryParametersAll['excludedFoodIds'], [
        '1',
        '2',
      ]);
    });
  }
  final operations =
      <(String, Future<dynamic> Function(ApiFoodRepository), String)>[
        (
          '일반 추천',
          (repository) => repository.getRecommendedFoods(),
          '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '개인화 추천',
          (repository) => repository.getPersonalizedRecommendedFoods(),
          '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '추천 설정',
          (repository) => repository.getRecommendationPreferences(),
          '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '검색',
          (repository) => repository.searchFoods(const FoodSearchFilter()),
          '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '검색 조건',
          (repository) => repository.getFoodSearchOptions(),
          '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '검색 건수',
          (repository) => repository.countFoods(const FoodSearchFilter()),
          '조회 대상 건수를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '상세',
          (repository) => repository.getFoodDetail(mockFoods.first),
          '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '좋아요 목록',
          (repository) => repository.getLikedFoods(),
          '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
        (
          '먹방',
          (repository) => repository.getMukbangVideos(mockFoods.first),
          '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
      ];
  for (final (label, operation, message) in operations) {
    for (final failure in ['connection', 'timeout', 'http', 'format']) {
      test('$label $failure 오류는 기능별 재시도 안내 표시', () async {
        final repository = ApiFoodRepository(
          sessionStore: MemoryAuthSessionStore()
            ..saveAccessToken('access-token'),
          apiClient: failure == 'connection'
              ? _ThrowingApiClient(
                  const ApiConnectionException('internal-reason'),
                )
              : failure == 'timeout'
              ? _ThrowingApiClient(const ApiTimeoutException('internal-reason'))
              : _FakeApiClient(
                  ApiResponse(
                    statusCode: failure == 'http' ? 503 : 200,
                    body: 'internal-sensitive-reason',
                  ),
                ),
        );

        await expectLater(
          operation(repository),
          throwsA(
            isA<FoodApiException>().having(
              (error) => error.message,
              'message',
              failure == 'connection' &&
                      label.contains('추천') &&
                      !label.contains('설정')
                  ? '음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.'
                  : message,
            ),
          ),
        );
      });
    }
  }

  test('CloudFront 절대 이미지 URL은 API 주소를 붙이지 않고 보존', () async {
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      apiClient: _FakeApiClient(
        const ApiResponse(
          statusCode: 200,
          body: '''
            [{
              "id": 1,
              "name": "김치전",
              "cuisineType": "KR",
              "shortDescription": "바삭한 전",
              "imageUrl": "https://images.example.com/assets/images/foods/kimchi-jeon.png"
            }]
          ''',
        ),
      ),
    );

    final foods = await repository.getRecommendedFoods();

    expect(
      foods.single.imageUrl,
      'https://images.example.com/assets/images/foods/kimchi-jeon.png',
    );
  });

  test('주입한 API 클라이언트로 추천 음식 요청과 응답 변환', () async {
    final apiClient = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body: '''
          [{
            "id": 1,
            "name": "김치찌개",
            "cuisineType": "한국",
            "shortDescription": "매콤한 찌개",
            "imageUrl": "/images/kimchi.jpg"
          }]
        ''',
      ),
    );
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      apiClient: apiClient,
    );

    final foods = await repository.getRecommendedFoods();

    expect(foods.single.name, '김치찌개');
    expect(foods.single.imageUrl, 'https://api.example.com/images/kimchi.jpg');
    expect(apiClient.lastRequest?.method, ApiHttpMethod.get);
    expect(apiClient.lastRequest?.uri.path, '/api/foods/recommendations');
    expect(apiClient.lastRequest?.uri.queryParameters['limit'], '10');
  });

  test('공통 전송 계층의 연결 오류를 음식 API 오류로 변환', () async {
    final repository = ApiFoodRepository(
      apiClient: _ThrowingApiClient(const ApiConnectionException('연결 실패')),
    );

    await expectLater(
      repository.getRecommendedFoods(),
      throwsA(
        isA<FoodApiException>().having(
          (error) => error.message,
          'message',
          '음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.',
        ),
      ),
    );
  });

  for (final personalized in [false, true]) {
    test('${personalized ? '개인화' : '일반'} 추천 시간 초과 시 재시도 안내 문구 반환', () async {
      final repository = ApiFoodRepository(
        sessionStore: MemoryAuthSessionStore()..saveAccessToken('access-token'),
        apiClient: _ThrowingApiClient(const ApiTimeoutException('시간 초과')),
      );

      await expectLater(
        personalized
            ? repository.getPersonalizedRecommendedFoods()
            : repository.getRecommendedFoods(),
        throwsA(
          isA<FoodApiException>().having(
            (error) => error.message,
            'message',
            '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.',
          ),
        ),
      );
    });
  }

  test('인증 토큰과 확정 검색 조건으로 검색 이력을 저장', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final apiClient = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body:
            '{"searchSessionId":"session-id","duplicate":false,'
            '"searchedAt":"2026-07-29T00:00:00Z"}',
      ),
    );
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: apiClient,
    );

    final result = await repository.recordFoodSearch(
      filter: const FoodSearchFilter(query: ' 라멘 ', cuisineTypeCodes: ['JP']),
      resultCount: 3,
    );

    expect(result.searchSessionId, 'session-id');
    expect(apiClient.lastRequest?.method, ApiHttpMethod.post);
    expect(apiClient.lastRequest?.uri.path, '/api/me/food-searches');
    expect(apiClient.lastRequest?.accessToken, 'access-token');
    expect(apiClient.lastRequest?.jsonBody, {
      'query': '라멘',
      'cuisineTypeCodes': ['JP'],
      'categoryCodes': <String>[],
      'tagCodes': <String>[],
      'resultCount': 3,
    });
  });

  test('미동의 확정 검색 응답은 검색 세션 없이 반환', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: _FakeApiClient(
        const ApiResponse(
          statusCode: 200,
          body:
              '{"searchSessionId":null,"duplicate":false,'
              '"searchedAt":null,"recorded":false}',
        ),
      ),
    );

    final result = await repository.recordFoodSearch(
      filter: const FoodSearchFilter(query: '라멘'),
      resultCount: 3,
    );

    expect(result.recorded, isFalse);
    expect(result.searchSessionId, isNull);
    expect(result.searchedAt, isNull);
  });

  test('확정 검색 세션과 결과 위치로 음식 선택 이벤트를 저장', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final apiClient = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body:
            '{"eventId":"event-id","duplicate":false,'
            '"occurredAt":"2026-07-29T00:00:00Z"}',
      ),
    );
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: apiClient,
    );

    await repository.recordFoodSelection(
      searchSessionId: 'session-id',
      eventId: 'event-id',
      foodId: '42',
      position: 2,
    );

    expect(
      apiClient.lastRequest?.uri.path,
      '/api/me/food-searches/session-id/selections',
    );
    expect(apiClient.lastRequest?.jsonBody, {
      'eventId': 'event-id',
      'foodId': 42,
      'position': 2,
    });
  });

  test('로그인 회원의 추천 요청에 인증 토큰을 전달', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final apiClient = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body: '[]',
        headers: {'x-recommendation-exposure-id': 'exposure-id'},
      ),
    );
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: apiClient,
    );

    final result = await repository.getPersonalizedRecommendedFoods();

    expect(result.foods, isEmpty);
    expect(result.exposureId, 'exposure-id');
    expect(apiClient.lastRequest?.method, ApiHttpMethod.get);
    expect(apiClient.lastRequest?.uri.path, '/api/foods/recommendations');
    expect(apiClient.lastRequest?.accessToken, 'access-token');
  });

  test('추천 노출 식별자와 현재 위치로 추천 선택 이벤트를 저장', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final apiClient = _FakeApiClient(
      const ApiResponse(
        statusCode: 200,
        body:
            '{"eventId":"event-id","duplicate":false,'
            '"occurredAt":"2026-07-29T00:00:00Z"}',
      ),
    );
    final repository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: apiClient,
    );

    await repository.recordRecommendationSelection(
      exposureId: 'exposure-id',
      eventId: 'event-id',
      foodId: '42',
      position: 1,
    );

    expect(
      apiClient.lastRequest?.uri.path,
      '/api/me/food-searches/recommendation-exposures/'
      'exposure-id/selections',
    );
    expect(apiClient.lastRequest?.jsonBody, {
      'eventId': 'event-id',
      'foodId': 42,
      'position': 1,
    });
  });

  test('선택 이벤트 전송 실패 후 같은 eventId로 재전송', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final store = MemoryPendingBehaviorEventStore();
    final queue = PendingBehaviorEventQueue(store: store);
    final failedRepository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: _ThrowingApiClient(const ApiConnectionException('연결 실패')),
      pendingBehaviorEventQueue: queue,
    );

    await expectLater(
      failedRepository.recordFoodSelection(
        searchSessionId: 'session-id',
        eventId: 'event-id',
        foodId: '42',
        position: 2,
      ),
      throwsA(isA<FoodApiException>()),
    );
    expect((await store.read()).single.eventId, 'event-id');
    expect((await store.read()).single.attemptCount, 1);

    final apiClient = _FakeApiClient(
      const ApiResponse(statusCode: 200, body: '{}'),
    );
    final restoredRepository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: apiClient,
      pendingBehaviorEventQueue: PendingBehaviorEventQueue(store: store),
    );

    await restoredRepository.flushPendingBehaviorEvents();

    expect(apiClient.lastRequest?.jsonBody?['eventId'], 'event-id');
    expect(await store.read(), isEmpty);
  });

  test('동의 철회로 큐를 삭제한 뒤에는 이전 행동 이벤트를 재전송하지 않음', () async {
    final sessionStore = MemoryAuthSessionStore()
      ..saveAccessToken('access-token');
    final store = MemoryPendingBehaviorEventStore();
    final queue = PendingBehaviorEventQueue(store: store);
    final failedRepository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: _ThrowingApiClient(const ApiConnectionException('연결 실패')),
      pendingBehaviorEventQueue: queue,
    );
    await expectLater(
      failedRepository.recordRecommendationSelection(
        exposureId: 'exposure-id',
        eventId: 'event-id',
        foodId: '42',
        position: 1,
      ),
      throwsA(isA<FoodApiException>()),
    );
    expect(await store.read(), hasLength(1));

    await failedRepository.clearPendingBehaviorEvents();
    final recordingClient = _RecordingApiClient();
    final restoredRepository = ApiFoodRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
      sessionStore: sessionStore,
      apiClient: recordingClient,
      pendingBehaviorEventQueue: PendingBehaviorEventQueue(store: store),
    );

    await restoredRepository.flushPendingBehaviorEvents();

    expect(await store.read(), isEmpty);
    expect(recordingClient.requests, isEmpty);
  });
}

class _FakeApiClient implements ApiClient {
  _FakeApiClient(this.response);

  final ApiResponse response;
  ApiRequest? lastRequest;

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    lastRequest = request;
    return response;
  }
}

class _ThrowingApiClient implements ApiClient {
  _ThrowingApiClient(this.error);

  final Object error;

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    throw error;
  }
}

class _RecordingApiClient implements ApiClient {
  final List<ApiRequest> requests = [];

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    requests.add(request);
    return const ApiResponse(statusCode: 200, body: '{}');
  }
}
