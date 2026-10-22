import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/repositories/api_client.dart';

void main() {
  test('기본 타임아웃은 Debug에서 Backend 중단 시간을 허용', () {
    expect(
      const IoApiClient().timeout,
      kDebugMode ? IoApiClient.debugTimeout : IoApiClient.productionTimeout,
    );
    expect(IoApiClient.debugTimeout, const Duration(minutes: 10));
    expect(IoApiClient.productionTimeout, const Duration(seconds: 5));
  });

  test('HTTP 메서드와 Bearer 인증 헤더를 전송', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    late String receivedMethod;
    late String? receivedAuthorization;
    server.listen((request) async {
      receivedMethod = request.method;
      receivedAuthorization = request.headers.value(
        HttpHeaders.authorizationHeader,
      );
      request.response
        ..statusCode = HttpStatus.ok
        ..write('ok');
      await request.response.close();
    });

    final response = await const IoApiClient().send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: _serverUri(server, '/foods'),
        accessToken: 'access-token',
      ),
    );

    expect(receivedMethod, ApiHttpMethod.get.value);
    expect(receivedAuthorization, 'Bearer access-token');
    expect(response.statusCode, HttpStatus.ok);
    expect(response.body, 'ok');
  });

  test('JSON Content-Type과 요청 본문을 전송', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    late ContentType? receivedContentType;
    late Object? receivedBody;
    server.listen((request) async {
      receivedContentType = request.headers.contentType;
      receivedBody = jsonDecode(await utf8.decoder.bind(request).join());
      request.response.statusCode = HttpStatus.noContent;
      await request.response.close();
    });

    await const IoApiClient().send(
      ApiRequest(
        method: ApiHttpMethod.post,
        uri: _serverUri(server, '/auth'),
        jsonBody: const {'refreshToken': 'refresh-token'},
      ),
    );

    expect(receivedContentType?.mimeType, ContentType.json.mimeType);
    expect(receivedBody, {'refreshToken': 'refresh-token'});
  });

  test('응답 지연을 타임아웃 오류로 변환', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      await Future<void>.delayed(const Duration(milliseconds: 100));
      await request.response.close();
    });

    await expectLater(
      const IoApiClient(timeout: Duration(milliseconds: 10)).send(
        ApiRequest(method: ApiHttpMethod.get, uri: _serverUri(server, '/slow')),
      ),
      throwsA(isA<ApiTimeoutException>()),
    );
  });
}

Uri _serverUri(HttpServer server, String path) {
  return Uri.parse('http://${server.address.host}:${server.port}$path');
}
