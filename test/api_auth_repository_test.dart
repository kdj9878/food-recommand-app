import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/repositories/api_auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';

void main() {
  test('Refresh Token이 없으면 게스트 상태로 복원한다', () async {
    final store = MemoryAuthSessionStore();
    final repository = _repository(store, 'http://127.0.0.1:1');

    final profile = await repository.restoreSession();

    expect(profile, isNull);
    expect(store.accessToken, isNull);
  });

  test('Refresh Token을 회전하고 JWT 프로필을 복원한다', () async {
    final store = MemoryAuthSessionStore();
    await store.saveRefreshToken('old-refresh-token');
    String? receivedRefreshToken;
    String? profileAuthorization;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      if (request.uri.path == '/api/auth/sso/token/refresh') {
        final body = jsonDecode(await utf8.decoder.bind(request).join());
        receivedRefreshToken =
            (body as Map<String, Object?>)['refreshToken'] as String?;
        request.response.write(
          jsonEncode({
            'accessToken': 'new-access-token',
            'refreshToken': 'new-refresh-token',
            'accessTokenExpiresIn': 1800,
            'refreshTokenExpiresIn': 2592000,
          }),
        );
      } else if (request.uri.path == '/api/me/profile') {
        profileAuthorization = request.headers.value(
          HttpHeaders.authorizationHeader,
        );
        request.response.write(
          jsonEncode({'name': '민지', 'gender': 'F', 'birthYear': 1995}),
        );
      } else {
        request.response.statusCode = HttpStatus.notFound;
      }
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    final profile = await repository.restoreSession();

    expect(receivedRefreshToken, 'old-refresh-token');
    expect(store.accessToken, 'new-access-token');
    expect(await store.readRefreshToken(), 'new-refresh-token');
    expect(profileAuthorization, 'Bearer new-access-token');
    expect(profile?.isLoggedIn, isTrue);
    expect(profile?.name, '민지');
    expect(profile?.gender, 'F');
    expect(profile?.birthYear, 1995);
  });

  test('Refresh Token 인증 실패 시 저장된 세션을 삭제한다', () async {
    final store = MemoryAuthSessionStore();
    store.saveAccessToken('expired-access-token');
    await store.saveRefreshToken('expired-refresh-token');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.statusCode = HttpStatus.unauthorized;
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({'message': 'Refresh token이 만료되었습니다.'}),
      );
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    final profile = await repository.restoreSession();

    expect(profile, isNull);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });

  test('Refresh 성공 후 프로필 API 장애가 발생해도 갱신된 세션은 유지한다', () async {
    final store = MemoryAuthSessionStore();
    await store.saveRefreshToken('old-refresh-token');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      if (request.uri.path == '/api/auth/sso/token/refresh') {
        request.response.write(
          jsonEncode({
            'accessToken': 'new-access-token',
            'refreshToken': 'new-refresh-token',
          }),
        );
      } else {
        request.response.statusCode = HttpStatus.internalServerError;
        request.response.write('{}');
      }
      await request.response.close();
    });

    await expectLater(
      _repository(store, 'http://127.0.0.1:${server.port}').restoreSession(),
      throwsA(isA<SessionRestoreException>()),
    );
    expect(store.accessToken, 'new-access-token');
    expect(await store.readRefreshToken(), 'new-refresh-token');
  });

  test('Secure Storage 읽기 예외가 발생해도 게스트 상태로 복원한다', () async {
    final store = _FailingSecureStore();
    store.saveAccessToken('stale-access-token');
    final repository = _repository(store, 'http://127.0.0.1:1');

    final profile = await repository.restoreSession();

    expect(profile, isNull);
    expect(store.accessToken, isNull);
  });

  test('로그인 중 Secure Storage 저장이 실패하면 Access Token을 남기지 않는다', () async {
    final store = _FailingWriteSecureStore()
      ..saveAccessToken('stale-access-token');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'registered': true,
          'name': '민지',
          'gender': 'F',
          'birthYear': 1995,
          'accessToken': 'new-access-token',
          'refreshToken': 'new-refresh-token',
        }),
      );
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: const _SuccessfulAuthenticator(),
      deviceId: 'device-1',
      platform: 'android',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
    );

    await expectLater(
      repository.signInWithProvider(AuthProvider.google),
      throwsA(isA<AuthException>()),
    );

    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
  });
}

ApiAuthRepository _repository(AuthSessionStore store, String baseUrl) {
  return ApiAuthRepository(
    authenticator: const _UnusedAuthenticator(),
    deviceId: 'device-1',
    platform: 'android',
    apiConfig: ApiConfig(baseUrl: baseUrl),
    sessionStore: store,
  );
}

class _FailingSecureStore extends MemoryAuthSessionStore {
  @override
  Future<String?> readRefreshToken() {
    throw SessionStorageException(
      SessionStorageOperation.read,
      StateError('secure storage unavailable'),
      StackTrace.current,
    );
  }

  @override
  Future<void> deleteRefreshToken() {
    throw SessionStorageException(
      SessionStorageOperation.delete,
      StateError('secure storage unavailable'),
      StackTrace.current,
    );
  }

  @override
  Future<void> clearSession() async {
    clearAccessToken();
  }
}

class _FailingWriteSecureStore extends MemoryAuthSessionStore {
  @override
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  }) async {
    await clearSession();
    throw SessionStorageException(
      SessionStorageOperation.write,
      StateError('secure storage unavailable'),
      StackTrace.current,
    );
  }
}

class _SuccessfulAuthenticator implements SsoAuthenticator {
  const _SuccessfulAuthenticator();

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    return SsoAccount(
      provider: provider,
      externalId: 'external-1',
      email: 'user@example.com',
      displayName: 'Google User',
      idToken: 'id-token',
    );
  }

  @override
  Future<void> signOut() async {}
}

class _UnusedAuthenticator implements SsoAuthenticator {
  const _UnusedAuthenticator();

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) {
    throw UnsupportedError('자동 복원에서는 SSO 인증기를 사용하지 않습니다.');
  }

  @override
  Future<void> signOut() async {}
}
