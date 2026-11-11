import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/auth_token_refresh_service.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'dart:async';

void main() {
  for (final error in [
    const ApiConnectionException(SocketException('offline')),
    ApiTimeoutException(TimeoutException('timeout')),
  ]) {
    test('426과 달리 통신 실패는 기존 세션 정리 정책 유지 ${error.runtimeType}', () async {
      final store = MemoryAuthSessionStore();
      await store.saveSession(
        accessToken: 'old-access',
        refreshToken: 'old-refresh',
      );
      final service = AuthTokenRefreshService(
        apiConfig: const ApiConfig(),
        sessionStore: store,
        apiClient: _FailingClient(error),
      );
      expect(await service.refresh(), isFalse);
      expect(store.accessToken, isNull);
      expect(await store.readRefreshToken(), isNull);
    });
  }

  test('세션 삭제 실패도 갱신 실패로 종료하고 메모리 토큰 비공개', () async {
    final store = _ClearFailureStore();
    await store.saveSession(
      accessToken: 'old-access',
      refreshToken: 'old-refresh',
    );
    final service = AuthTokenRefreshService(
      apiConfig: const ApiConfig(),
      sessionStore: store,
      apiClient: const _FailingClient(
        ApiConnectionException(SocketException('offline')),
      ),
    );
    expect(await service.refresh(), isFalse);
    expect(store.clearCalls, 1);
    expect(store.accessToken, isNull);
  });

  for (final invalidate in [false, true]) {
    test('426 갱신 거부 시 기존 인증 정보 보존 (무효화: $invalidate)', () async {
      final store = MemoryAuthSessionStore();
      await store.saveSession(
        accessToken: 'old-access',
        refreshToken: 'old-refresh',
      );
      final received = Completer<void>();
      final respond = Completer<void>();
      final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      addTearDown(() => server.close(force: true));
      server.listen((request) async {
        received.complete();
        await respond.future;
        request.response.statusCode = 426;
        await request.response.close();
      });
      final service = _service(store, server.port);
      final refreshing = service.refresh();
      final assertion = invalidate
          ? null
          : expectLater(refreshing, throwsA(isA<AppUpdateRequiredException>()));
      await received.future;
      final invalidating = invalidate ? service.invalidate() : null;
      respond.complete();
      if (assertion != null) await assertion;
      if (invalidate) {
        expect(await refreshing, isFalse);
        await invalidating;
      }
      expect(store.accessToken, 'old-access');
      expect(await store.readRefreshToken(), 'old-refresh');
    });
  }

  test('동시 refresh 호출은 하나의 rotation 요청을 공유한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('old-access');
    await store.saveRefreshToken('old-refresh');
    var requestCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestCount++;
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
    final service = _service(store, server.port);

    final results = await Future.wait([service.refresh(), service.refresh()]);

    expect(results, [isTrue, isTrue]);
    expect(requestCount, 1);
    expect(store.accessToken, 'new-access');
    expect(await store.readRefreshToken(), 'new-refresh');
  });

  test('잘못된 refresh 응답이면 로컬 세션을 정리한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('old-access');
    await store.saveRefreshToken('old-refresh');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      request.response.write('not-json');
      await request.response.close();
    });

    final refreshed = await _service(store, server.port).refresh();

    expect(refreshed, isFalse);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('Secure Storage 저장 실패 시 Access Token을 공개하지 않고 세션을 정리한다', () async {
    final store = _RecordingFailingStore()..saveAccessToken('old-access');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'accessToken': 'new-access',
          'refreshToken': 'new-refresh',
        }),
      );
      await request.response.close();
    });

    final refreshed = await _service(store, server.port).refresh();

    expect(refreshed, isFalse);
    expect(store.savedAccessTokens, ['old-access']);
    expect(store.accessToken, isNull);
  });

  test('세션 무효화 이후 도착한 refresh 응답은 저장하지 않는다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('old-access');
    await store.saveRefreshToken('old-refresh');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      await Future<void>.delayed(const Duration(milliseconds: 40));
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'accessToken': 'late-access',
          'refreshToken': 'late-refresh',
        }),
      );
      await request.response.close();
    });
    final service = _service(store, server.port);

    final refreshing = service.refresh();
    await Future<void>.delayed(const Duration(milliseconds: 10));
    final invalidated = service.invalidate();
    await store.clearSession();
    await invalidated;

    expect(await refreshing, isFalse);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('무효화된 refresh의 늦은 실패는 새 세션을 삭제하지 않는다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('old-access');
    await store.saveRefreshToken('old-refresh');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      await Future<void>.delayed(const Duration(milliseconds: 40));
      request.response.statusCode = HttpStatus.internalServerError;
      await request.response.close();
    });
    final service = _service(store, server.port);

    final refreshing = service.refresh();
    await Future<void>.delayed(const Duration(milliseconds: 10));
    final invalidated = service.invalidate();
    await store.saveSession(
      accessToken: 'new-login-access',
      refreshToken: 'new-login-refresh',
    );
    await invalidated;

    expect(await refreshing, isFalse);
    expect(store.accessToken, 'new-login-access');
    expect(await store.readRefreshToken(), 'new-login-refresh');
  });
}

AuthTokenRefreshService _service(AuthSessionStore store, int port) {
  return AuthTokenRefreshService(
    apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:$port'),
    sessionStore: store,
  );
}

class _RecordingFailingStore extends MemoryAuthSessionStore {
  final List<String> savedAccessTokens = [];

  @override
  void saveAccessToken(String accessToken) {
    savedAccessTokens.add(accessToken);
    super.saveAccessToken(accessToken);
  }

  @override
  Future<String?> readRefreshToken() async => 'old-refresh';

  @override
  Future<void> saveRefreshToken(String token) {
    throw SessionStorageException(
      SessionStorageOperation.write,
      StateError('secure storage unavailable'),
      StackTrace.current,
    );
  }
}

class _FailingClient implements ApiClient {
  const _FailingClient(this.error);
  final Object error;
  @override
  Future<ApiResponse> send(ApiRequest request) async => throw error;
}

class _ClearFailureStore extends MemoryAuthSessionStore {
  int clearCalls = 0;
  @override
  Future<void> clearSession() async {
    clearCalls++;
    clearAccessToken();
    throw SessionStorageException(
      SessionStorageOperation.delete,
      StateError('secure storage unavailable'),
      StackTrace.current,
    );
  }
}
