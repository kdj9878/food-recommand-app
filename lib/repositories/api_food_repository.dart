import 'dart:async';
import 'dart:convert';
import 'dart:io';

import '../config/api_config.dart';
import '../models/food_item.dart';
import '../models/mukbang_video.dart';
import '../models/sort_option.dart';
import 'api_response_parser.dart';
import 'food_repository.dart';

/// 백엔드 추천 음식 API에서 음식 데이터를 가져오는 저장소입니다.
class ApiFoodRepository implements FoodRepository {
  /// 추천 음식 API 저장소를 만듭니다.
  const ApiFoodRepository({ApiConfig apiConfig = const ApiConfig()})
    : _apiConfig = apiConfig;

  static const _requestTimeout = Duration(seconds: 5);

  final ApiConfig _apiConfig;

  @override
  Future<List<FoodItem>> getRecommendedFoods() async {
    final uri = Uri.parse(
      '${_apiConfig.baseUrl}/api/foods/recommendations?limit=10',
    );
    final decoded = await _getJsonList(
      uri,
      requestFailureMessage: '추천 음식 정보를 불러오지 못했습니다.',
      connectionFailureMessage: '추천 음식 서버에 연결할 수 없습니다.',
      timeoutMessage: '추천 음식 서버 응답이 지연되고 있습니다.',
      formatFailureMessage: '추천 음식 응답 형식이 올바르지 않습니다.',
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_foodFromJson)
        .toList();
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
      requestFailureMessage: '먹방 영상 정보를 불러오지 못했습니다.',
      connectionFailureMessage: '먹방 영상 서버에 연결할 수 없습니다.',
      timeoutMessage: '먹방 영상 서버 응답이 지연되고 있습니다.',
      formatFailureMessage: '먹방 영상 응답 형식이 올바르지 않습니다.',
    );

    return decoded
        .whereType<Map<String, Object?>>()
        .map(_mukbangVideoFromJson)
        .toList();
  }

  Future<List<Object?>> _getJsonList(
    Uri uri, {
    required String requestFailureMessage,
    required String connectionFailureMessage,
    required String timeoutMessage,
    required String formatFailureMessage,
  }) async {
    final client = HttpClient();
    client.connectionTimeout = _requestTimeout;
    try {
      final request = await client.getUrl(uri).timeout(_requestTimeout);
      final response = await request.close().timeout(_requestTimeout);
      final body = await response
          .transform(utf8.decoder)
          .join()
          .timeout(_requestTimeout);
      if (response.statusCode < 200 || response.statusCode >= 300) {
        throw FoodApiException(requestFailureMessage);
      }

      final decoded = jsonDecode(body);
      if (decoded is! List) {
        throw FoodApiException(formatFailureMessage);
      }

      return decoded;
    } on SocketException {
      throw FoodApiException(connectionFailureMessage);
    } on TimeoutException {
      throw FoodApiException(timeoutMessage);
    } on FormatException {
      throw FoodApiException(formatFailureMessage);
    } on ApiResponseFormatException catch (error) {
      throw FoodApiException(error.message);
    } on HttpException {
      throw FoodApiException(connectionFailureMessage);
    } finally {
      client.close(force: true);
    }
  }

  FoodItem _foodFromJson(Map<String, Object?> json) {
    final id = ApiResponseParser.requiredString(json, 'id');
    final name = _requiredString(json, 'name');
    final category = _requiredString(json, 'category');
    final shortDescription =
        ApiResponseParser.optionalString(json, 'shortDescription') ??
        _requiredString(json, 'short_description');
    final imageUrl = _resolveBackendUrl(_requiredString(json, 'imageUrl'));
    return FoodItem(
      id: id,
      name: name,
      category: category,
      shortDescription: shortDescription,
      description: shortDescription,
      imageUrl: imageUrl,
      tags: [category, name],
      videos: const [],
      recipeSteps: const [],
    );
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

  String _requiredString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: '추천 음식 응답 형식이 올바르지 않습니다.',
    );
  }

  String _requiredMukbangVideoString(Map<String, Object?> json, String key) {
    return ApiResponseParser.requiredString(
      json,
      key,
      errorMessage: '먹방 영상 응답 형식이 올바르지 않습니다.',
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
}

/// 추천 음식 API 호출 실패를 나타냅니다.
class FoodApiException implements Exception {
  /// 예외 메시지를 가진 API 예외를 만듭니다.
  const FoodApiException(this.message);

  /// 사용자에게 표시할 메시지입니다.
  final String message;

  @override
  String toString() => message;
}
