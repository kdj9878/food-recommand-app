import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/api_food_repository.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';

void main() {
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
          '추천 음식 서버에 연결할 수 없습니다.',
        ),
      ),
    );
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
