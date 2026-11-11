import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/config/development_api_proxy.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/models/app_client_metadata.dart';
import 'package:recommend_food_app/services/app_version_signals.dart';

void main() {
  test('앱 버전 헤더를 전송하고 426만 전체 업데이트 신호로 전달', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    final received = <String?>[];
    server.listen((request) async {
      received.add(request.headers.value('X-App-Platform'));
      received.add(request.headers.value('X-App-Version'));
      request.response.statusCode = request.uri.path == '/unauthorized'
          ? 401
          : 426;
      await request.response.close();
    });
    const metadata = AppClientMetadata(platform: 'ios', version: '1.0.1');
    const client = IoApiClient(appMetadata: metadata);
    final previous = AppVersionSignals.rejectedRequests.value;
    final response = await client.send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: _serverUri(server, '/protected'),
      ),
    );
    expect(response.statusCode, 426);
    expect(received, ['ios', '1.0.1']);
    expect(AppVersionSignals.rejectedRequests.value, previous + 1);
    await client.send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: _serverUri(server, '/unauthorized'),
      ),
    );
    await client.send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: _serverUri(server, '/api/app/version-policy'),
      ),
    );
    expect(AppVersionSignals.rejectedRequests.value, previous + 1);
  });

  test('기본 클라이언트도 시작 시 설정된 앱 버전 정보 공유', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    addTearDown(() => AppClientMetadata.current = null);
    AppClientMetadata.current = const AppClientMetadata(
      platform: 'android',
      version: '1.2.3',
    );
    String? platform;
    server.listen((request) async {
      platform = request.headers.value('X-App-Platform');
      await request.response.close();
    });
    await const IoApiClient().send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: _serverUri(server, '/api/test'),
      ),
    );
    expect(platform, 'android');
  });
  test('프록시를 경유하여 동의 조회 실패 응답을 전달', () async {
    final proxyServer = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => proxyServer.close(force: true));
    late Uri receivedUri;
    proxyServer.listen((request) async {
      receivedUri = request.uri;
      request.response
        ..statusCode = HttpStatus.serviceUnavailable
        ..write('consent lookup blocked');
      await request.response.close();
    });
    final target = Uri.parse(
      'http://backend.invalid:8080/api/me/privacy/optional-consents',
    );
    final response = await IoApiClient(
      proxy: DevelopmentApiProxy(address: '127.0.0.1:${proxyServer.port}'),
    ).send(ApiRequest(method: ApiHttpMethod.get, uri: target));
    expect(receivedUri, target);
    expect(response.statusCode, HttpStatus.serviceUnavailable);
    expect(response.body, 'consent lookup blocked');
  });

  test('프록시 연결 실패 시 Backend로 직접 우회하지 않음', () async {
    final backend = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => backend.close(force: true));
    var directRequests = 0;
    backend.listen((request) async {
      directRequests++;
      await request.response.close();
    });
    final unused = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final unusedPort = unused.port;
    await unused.close(force: true);
    await expectLater(
      IoApiClient(
        proxy: DevelopmentApiProxy(address: '127.0.0.1:$unusedPort'),
      ).send(
        ApiRequest(
          method: ApiHttpMethod.get,
          uri: _serverUri(backend, '/api/me/privacy/optional-consents'),
        ),
      ),
      throwsA(isA<ApiConnectionException>()),
    );
    expect(directRequests, 0);
  });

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
