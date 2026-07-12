import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/authenticated_request_executor.dart';
import 'package:recommend_food_app/repositories/api_food_repository.dart';

void main() {
  test('동시 401은 한 번만 refresh하고 각 요청을 한 번 재시도한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('refresh-token');
    var refreshCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      refreshCount++;
      await Future<void>.delayed(const Duration(milliseconds: 30));
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'accessToken': 'new-access',
          'refreshToken': 'new-refresh',
        }),
      );
      await request.response.close();
    });
    final executor = AuthenticatedRequestExecutor(
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
    );
    var firstAttempts = 0;
    var secondAttempts = 0;

    Future<String> request(int id, String token) async {
      if (id == 1) firstAttempts++;
      if (id == 2) secondAttempts++;
      if (token == 'expired-access') throw const UnauthorizedRequestException();
      return token;
    }

    final results = await Future.wait([
      executor.execute((token) => request(1, token)),
      executor.execute((token) => request(2, token)),
    ]);

    expect(refreshCount, 1);
    expect(firstAttempts, 2);
    expect(secondAttempts, 2);
    expect(results, ['new-access', 'new-access']);
    expect(store.accessToken, 'new-access');
    expect(await store.readRefreshToken(), 'new-refresh');
  });

  test('재시도도 401이면 추가 refresh 없이 세션을 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('refresh-token');
    var refreshCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      refreshCount++;
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'accessToken': 'still-invalid-access',
          'refreshToken': 'new-refresh',
        }),
      );
      await request.response.close();
    });
    final executor = AuthenticatedRequestExecutor(
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
    );
    var attempts = 0;

    await expectLater(
      executor.execute<void>((_) async {
        attempts++;
        throw const UnauthorizedRequestException();
      }),
      throwsA(isA<SessionRefreshException>()),
    );

    expect(refreshCount, 1);
    expect(attempts, 2);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('refresh API가 실패하면 Access Token과 Refresh Token을 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('invalid-refresh');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.statusCode = HttpStatus.unauthorized;
      request.response.headers.contentType = ContentType.json;
      request.response.write('{}');
      await request.response.close();
    });
    final executor = AuthenticatedRequestExecutor(
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
    );

    await expectLater(
      executor.execute<void>((_) async {
        throw const UnauthorizedRequestException();
      }),
      throwsA(isA<SessionRefreshException>()),
    );

    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('Refresh Token이 없으면 남아 있는 Access Token을 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    final executor = AuthenticatedRequestExecutor(
      apiConfig: const ApiConfig(baseUrl: 'http://127.0.0.1:1'),
      sessionStore: store,
    );

    await expectLater(
      executor.execute<void>((_) async {
        throw const UnauthorizedRequestException();
      }),
      throwsA(isA<SessionRefreshException>()),
    );

    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('좋아요 API는 refresh 후 새 Bearer 토큰으로 원 요청을 재시도한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('refresh-token');
    var likedRequestCount = 0;
    var refreshCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      if (request.uri.path == '/api/auth/sso/token/refresh') {
        refreshCount++;
        request.response.write(
          jsonEncode({
            'accessToken': 'new-access',
            'refreshToken': 'new-refresh',
          }),
        );
      } else if (request.uri.path == '/api/me/liked-foods') {
        likedRequestCount++;
        final authorization = request.headers.value(
          HttpHeaders.authorizationHeader,
        );
        if (authorization == 'Bearer expired-access') {
          request.response.statusCode = HttpStatus.unauthorized;
          request.response.write('{}');
        } else {
          expect(authorization, 'Bearer new-access');
          request.response.write('[]');
        }
      }
      await request.response.close();
    });
    final apiConfig = ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}');
    final executor = AuthenticatedRequestExecutor(
      apiConfig: apiConfig,
      sessionStore: store,
    );
    final repository = ApiFoodRepository(
      apiConfig: apiConfig,
      sessionStore: store,
      authenticatedRequestExecutor: executor,
    );

    final foods = await repository.getLikedFoods();

    expect(foods, isEmpty);
    expect(likedRequestCount, 2);
    expect(refreshCount, 1);
  });
}
