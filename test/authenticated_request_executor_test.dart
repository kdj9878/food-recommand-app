import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/auth_token_refresh_service.dart';
import 'package:recommend_food_app/repositories/authenticated_request_executor.dart';
import 'package:recommend_food_app/repositories/api_food_repository.dart';

void main() {
  test('401이면 refresh 후 새 Access Token으로 한 번 재시도한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('refresh-token');
    final refresher = _FakeTokenRefresher(store: store, succeeds: true);
    final executor = AuthenticatedRequestExecutor(
      sessionStore: store,
      tokenRefresher: refresher,
    );
    var attempts = 0;
    Future<String> request(String token) async {
      attempts++;
      if (token == 'expired-access') throw const UnauthorizedRequestException();
      return token;
    }

    final result = await executor.execute(request);

    expect(refresher.callCount, 1);
    expect(attempts, 2);
    expect(result, 'new-access');
    expect(store.accessToken, 'new-access');
    expect(await store.readRefreshToken(), 'new-refresh');
  });

  test('재시도도 401이면 추가 refresh 없이 세션을 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('refresh-token');
    final refresher = _FakeTokenRefresher(store: store, succeeds: true);
    final executor = AuthenticatedRequestExecutor(
      sessionStore: store,
      tokenRefresher: refresher,
    );
    var attempts = 0;

    await expectLater(
      executor.execute<void>((_) async {
        attempts++;
        throw const UnauthorizedRequestException();
      }),
      throwsA(isA<SessionRefreshException>()),
    );

    expect(refresher.callCount, 1);
    expect(attempts, 2);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('refresh API가 실패하면 Access Token과 Refresh Token을 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('expired-access');
    await store.saveRefreshToken('invalid-refresh');
    final refresher = _FakeTokenRefresher(store: store, succeeds: false);
    final executor = AuthenticatedRequestExecutor(
      sessionStore: store,
      tokenRefresher: refresher,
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
    final refresher = _FakeTokenRefresher(store: store, succeeds: false);
    final executor = AuthenticatedRequestExecutor(
      sessionStore: store,
      tokenRefresher: refresher,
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
          request.response.write(
            jsonEncode([
              {
                'id': 1,
                'name': '김치찌개',
                'cuisineType': '한식',
                'category': '국물',
                'shortDescription': '매콤한 찌개',
                'description': '김치로 끓인 찌개',
                'imageUrl': 'https://example.com/kimchi.jpg',
                'tags': ['매콤'],
                'videos': [],
              },
            ]),
          );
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

    expect(foods, hasLength(1));
    expect(foods.single.name, '김치찌개');
    expect(foods.single.cuisineType, '한식');
    expect(likedRequestCount, 2);
    expect(refreshCount, 1);
  });
}

class _FakeTokenRefresher implements AuthTokenRefresher {
  _FakeTokenRefresher({required this.store, required this.succeeds});

  final AuthSessionStore store;
  final bool succeeds;
  int callCount = 0;

  @override
  Future<bool> refresh() async {
    callCount++;
    await Future<void>.delayed(const Duration(milliseconds: 10));
    if (!succeeds) {
      await store.clearSession();
      return false;
    }
    await store.saveSession(
      accessToken: 'new-access',
      refreshToken: 'new-refresh',
    );
    return true;
  }

  @override
  Future<void> invalidate() async {}
}
