import 'dart:async';
import 'dart:convert';
import 'dart:io';

import '../config/api_constants.dart';

class ApiRequest {
  const ApiRequest({
    required this.method,
    required this.uri,
    this.accessToken,
    this.jsonBody,
  });

  final ApiHttpMethod method;
  final Uri uri;
  final String? accessToken;
  final Map<String, Object?>? jsonBody;
}

class ApiResponse {
  const ApiResponse({
    required this.statusCode,
    required this.body,
    this.headers = const {},
  });

  final int statusCode;
  final String body;
  final Map<String, String> headers;

  bool get isSuccessful => statusCode >= 200 && statusCode < 300;

  String? header(String name) => headers[name.toLowerCase()];
}

abstract interface class ApiClient {
  Future<ApiResponse> send(ApiRequest request);
}

class IoApiClient implements ApiClient {
  const IoApiClient({this.timeout = const Duration(seconds: 5)});

  final Duration timeout;

  @override
  Future<ApiResponse> send(ApiRequest apiRequest) async {
    final client = HttpClient()..connectionTimeout = timeout;
    try {
      final request = await client
          .openUrl(apiRequest.method.value, apiRequest.uri)
          .timeout(timeout);
      final accessToken = apiRequest.accessToken;
      if (accessToken != null) {
        request.headers.set(
          HttpHeaders.authorizationHeader,
          'Bearer $accessToken',
        );
      }
      final jsonBody = apiRequest.jsonBody;
      if (jsonBody != null) {
        request.headers.contentType = ContentType.json;
        request.write(jsonEncode(jsonBody));
      }

      final response = await request.close().timeout(timeout);
      final body = await response
          .transform(utf8.decoder)
          .join()
          .timeout(timeout);
      final headers = <String, String>{};
      response.headers.forEach((name, values) {
        headers[name.toLowerCase()] = values.join(',');
      });
      return ApiResponse(
        statusCode: response.statusCode,
        body: body,
        headers: headers,
      );
    } on SocketException catch (error) {
      throw ApiConnectionException(error);
    } on HttpException catch (error) {
      throw ApiConnectionException(error);
    } on TimeoutException catch (error) {
      throw ApiTimeoutException(error);
    } finally {
      client.close(force: true);
    }
  }
}

class ApiConnectionException implements Exception {
  const ApiConnectionException(this.cause);

  final Object cause;
}

class ApiTimeoutException implements Exception {
  const ApiTimeoutException(this.cause);

  final Object cause;
}
