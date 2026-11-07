import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/api_auth_repository.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/auth_token_refresh_service.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';

void main() {
  for (final error in [
    const ApiConnectionException('internal-sensitive-reason'),
    const ApiTimeoutException('internal-sensitive-reason'),
  ]) {
    test('인증 요청 ${error.runtimeType} 발생 시 내부 원인 미노출', () async {
      final repository = ApiAuthRepository(
        authenticator: _TestAuthenticator(
          account: const SsoAccount(
            provider: AuthProvider.google,
            idToken: 'id-token',
          ),
        ),
        deviceId: 'device-1',
        platform: 'ios',
        sessionStore: MemoryAuthSessionStore(),
        apiClient: _FailingApiClient(error),
      );
      await expectLater(
        repository.getConsentDocuments(),
        throwsA(
          isA<AuthException>().having(
            (error) => error.message,
            'message',
            '요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
          ),
        ),
      );
    });
  }

  for (final status in [400, 401, 403, 429, 500, 502, 503]) {
    test('인증 서버 $status 응답은 내부 사유 대신 안전한 안내만 표시', () async {
      final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      addTearDown(() => server.close(force: true));
      server.listen((request) async {
        await utf8.decoder.bind(request).join();
        request.response.statusCode = status;
        request.response.write('{"message":"internal-sensitive-reason"}');
        await request.response.close();
      });
      final store = MemoryAuthSessionStore();
      final repository = ApiAuthRepository(
        authenticator: _TestAuthenticator(
          account: const SsoAccount(
            provider: AuthProvider.google,
            idToken: 'id-token',
          ),
        ),
        deviceId: 'device-1',
        platform: 'ios',
        apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
        sessionStore: store,
      );

      await expectLater(
        repository.signInWithProvider(AuthProvider.google),
        throwsA(
          isA<AuthException>().having(
            (error) => error.message,
            'message',
            '요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
          ),
        ),
      );
      expect(store.accessToken, isNull);
      expect(await store.readRefreshToken(), isNull);
    });
  }

  test('Apple 로그인 요청에 authorization code와 원문 nonce를 전달한다', () async {
    Map<String, Object?>? requestBody;
    String? requestPath;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestPath = request.uri.path;
      requestBody =
          jsonDecode(await utf8.decoder.bind(request).join())
              as Map<String, Object?>;
      request.response.headers.contentType = ContentType.json;
      request.response.write(jsonEncode({'registered': false}));
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: _TestAuthenticator(
        account: const SsoAccount(
          provider: AuthProvider.apple,
          idToken: 'apple-id-token',
          authorizationCode: 'apple-authorization-code',
          rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
        ),
      ),
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: MemoryAuthSessionStore(),
    );

    await repository.signInWithProvider(AuthProvider.apple);

    expect(requestPath, '/api/auth/sso/apple/login');
    expect(requestBody, {
      'idToken': 'apple-id-token',
      'authorizationCode': 'apple-authorization-code',
      'rawNonce': 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
      'deviceId': 'device-1',
      'platform': 'ios',
    });
  });

  test('기존 Apple 회원 로그인은 프로필과 세션 토큰을 함께 저장한다', () async {
    final store = MemoryAuthSessionStore();
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      await utf8.decoder.bind(request).join();
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'registered': true,
          'gender': 'F',
          'birthYear': 1995,
          'accessToken': 'access-token',
          'refreshToken': 'refresh-token',
        }),
      );
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: _TestAuthenticator(
        account: const SsoAccount(
          provider: AuthProvider.apple,
          idToken: 'apple-id-token',
          authorizationCode: 'apple-authorization-code',
          rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
        ),
      ),
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
    );

    final session = await repository.signInWithProvider(AuthProvider.apple);

    expect(session.isRegistered, isTrue);
    expect(session.userProfile?.gender, 'F');
    expect(session.userProfile?.birthYear, 1995);
    expect(store.accessToken, 'access-token');
    expect(await store.readRefreshToken(), 'refresh-token');
  });

  test('회원가입 요청에 사용자가 확인하거나 동의한 현재 필수 문서 ID를 전달한다', () async {
    final store = MemoryAuthSessionStore();
    Map<String, Object?>? requestBody;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestBody =
          jsonDecode(await utf8.decoder.bind(request).join())
              as Map<String, Object?>;
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'gender': null,
          'birthYear': null,
          'accessToken': 'access-token',
          'refreshToken': 'refresh-token',
        }),
      );
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    await repository.signUp(
      SignUpProfile(
        account: const SsoAccount(
          provider: AuthProvider.google,
          externalId: 'external-1',
          email: 'user@example.com',
          idToken: 'id-token',
        ),
        requiredConsentDocumentIds: const [
          '11111111-1111-1111-1111-111111111111',
        ],
      ),
    );

    expect(requestBody?['requiredConsentDocumentIds'], [
      '11111111-1111-1111-1111-111111111111',
    ]);
    expect(requestBody, isNot(contains('externalId')));
    expect(requestBody, isNot(contains('email')));
    expect(requestBody, isNot(contains('displayName')));
    expect(requestBody, isNot(contains('name')));
  });

  test('Apple 가입 code가 만료되면 새 Apple 인증으로 한 번 재시도한다', () async {
    final requestBodies = <Map<String, Object?>>[];
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestBodies.add(
        jsonDecode(await utf8.decoder.bind(request).join())
            as Map<String, Object?>,
      );
      request.response.headers.contentType = ContentType.json;
      if (requestBodies.length == 1) {
        request.response.statusCode = HttpStatus.unauthorized;
        request.response.write(
          jsonEncode({'message': 'Apple 인증 정보가 만료되었습니다.'}),
        );
      } else {
        request.response.write(
          jsonEncode({
            'gender': null,
            'birthYear': null,
            'accessToken': 'access-token',
            'refreshToken': 'refresh-token',
          }),
        );
      }
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: _TestAuthenticator(
        account: const SsoAccount(
          provider: AuthProvider.apple,
          idToken: 'fresh-id-token',
          authorizationCode: 'fresh-code',
          rawNonce: 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
        ),
      ),
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: MemoryAuthSessionStore(),
    );

    await repository.signUp(
      SignUpProfile(
        account: const SsoAccount(
          provider: AuthProvider.apple,
          idToken: 'expired-id-token',
          authorizationCode: 'expired-code',
          rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
        ),
        requiredConsentDocumentIds: const ['terms'],
      ),
    );

    expect(requestBodies, hasLength(2));
    expect(requestBodies.first['authorizationCode'], 'expired-code');
    expect(requestBodies.last['authorizationCode'], 'fresh-code');
    expect(requestBodies.last['rawNonce'], 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb');
  });

  test('Apple 가입 재인증을 취소하면 가입 요청을 반복하지 않는다', () async {
    var requestCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestCount += 1;
      await utf8.decoder.bind(request).join();
      request.response.statusCode = HttpStatus.unauthorized;
      request.response.headers.contentType = ContentType.json;
      request.response.write(jsonEncode({'message': 'Apple 인증 정보가 만료되었습니다.'}));
      await request.response.close();
    });
    final authenticator = _NullAuthenticator();
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: MemoryAuthSessionStore(),
    );

    await expectLater(
      repository.signUp(
        SignUpProfile(
          account: const SsoAccount(
            provider: AuthProvider.apple,
            idToken: 'expired-id-token',
            authorizationCode: 'expired-code',
            rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
          ),
          requiredConsentDocumentIds: const ['terms'],
        ),
      ),
      throwsA(isA<AuthCanceledException>()),
    );

    expect(requestCount, 1);
    expect(authenticator.authenticateCount, 1);
  });

  test('Apple 가입 재인증 정보도 거부되면 두 번째 요청에서 종료한다', () async {
    var requestCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestCount += 1;
      await utf8.decoder.bind(request).join();
      request.response.statusCode = HttpStatus.unauthorized;
      request.response.headers.contentType = ContentType.json;
      request.response.write(jsonEncode({'message': 'Apple 인증 정보가 만료되었습니다.'}));
      await request.response.close();
    });
    final authenticator = _CountingAuthenticator(
      account: const SsoAccount(
        provider: AuthProvider.apple,
        idToken: 'fresh-id-token',
        authorizationCode: 'fresh-code',
        rawNonce: 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
      ),
    );
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: MemoryAuthSessionStore(),
    );

    await expectLater(
      repository.signUp(
        SignUpProfile(
          account: const SsoAccount(
            provider: AuthProvider.apple,
            idToken: 'expired-id-token',
            authorizationCode: 'expired-code',
            rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
          ),
          requiredConsentDocumentIds: const ['terms'],
        ),
      ),
      throwsA(isA<AuthException>()),
    );

    expect(requestCount, 2);
    expect(authenticator.authenticateCount, 1);
  });

  test('Refresh Token이 없으면 게스트 상태로 복원한다', () async {
    final store = MemoryAuthSessionStore();
    final repository = _repository(store, 'http://127.0.0.1:1');

    final profile = await repository.restoreSession();

    expect(profile, isNull);
    expect(store.accessToken, isNull);
  });

  test('현재 회원의 중요 필수 재동의 문서를 JWT로 조회한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    String? authorization;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      authorization = request.headers.value(HttpHeaders.authorizationHeader);
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode([
          {
            'id': '11111111-1111-1111-1111-111111111111',
            'type': 'SERVICE_TERMS',
            'version': '2026-09-01',
            'title': '서비스 이용약관',
            'required': true,
            'effectiveAt': '2026-08-31T15:00:00Z',
            'contentUrl': 'https://meochuri.xyz/legal/terms/2026-09-01',
          },
        ]),
      );
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    final documents = await repository.getPendingRequiredConsents();

    expect(authorization, 'Bearer access-token');
    expect(documents.single.id, '11111111-1111-1111-1111-111111111111');
    expect(documents.single.required, isTrue);
  });

  test('확인한 중요 필수 문서 ID 전체를 서버에 저장한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    Map<String, Object?>? requestBody;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestBody =
          jsonDecode(await utf8.decoder.bind(request).join())
              as Map<String, Object?>;
      request.response.statusCode = HttpStatus.noContent;
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    await repository.agreeToRequiredConsents(const [
      '11111111-1111-1111-1111-111111111111',
    ]);

    expect(requestBody?['documentIds'], [
      '11111111-1111-1111-1111-111111111111',
    ]);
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
    expect(profile?.name, '회원');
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
    final store = _TestSessionStore(failReadRefreshToken: true);
    store.saveAccessToken('stale-access-token');
    final repository = _repository(store, 'http://127.0.0.1:1');

    final profile = await repository.restoreSession();

    expect(profile, isNull);
    expect(store.accessToken, isNull);
  });

  test('로그인 중 Secure Storage 저장이 실패하면 Access Token을 남기지 않는다', () async {
    final store = _TestSessionStore(failSaveSession: true)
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
      authenticator: _TestAuthenticator(
        account: SsoAccount(
          provider: AuthProvider.google,
          externalId: 'external-1',
          email: 'user@example.com',
          displayName: 'Google User',
          idToken: 'id-token',
        ),
      ),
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

  test('로그아웃 시 공통 로컬 정리를 수행하고 서버 Refresh 세션을 폐기한다', () async {
    final store = _TestSessionStore()..saveAccessToken('access-token');
    await store.saveRefreshToken('refresh-token');
    final tokenRefresher = _TestTokenRefresher();
    final authenticator = _TestAuthenticator();
    var pendingBehaviorEventsCleared = false;
    String? receivedRefreshToken;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      final body = jsonDecode(await utf8.decoder.bind(request).join());
      receivedRefreshToken =
          (body as Map<String, Object?>)['refreshToken'] as String?;
      request.response.statusCode = HttpStatus.noContent;
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
      tokenRefresher: tokenRefresher,
      clearPendingBehaviorEvents: () async {
        pendingBehaviorEventsCleared = true;
      },
    );

    await repository.signOut();

    expect(tokenRefresher.invalidateCalled, isTrue);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
    expect(authenticator.signOutCalled, isTrue);
    expect(pendingBehaviorEventsCleared, isTrue);
    expect(receivedRefreshToken, 'refresh-token');
    expect(store.resetDeviceIdCount, 0);
  });

  test('회원 탈퇴 후 로컬 정리가 실패해도 정상 완료하고 나머지 정리를 시도한다', () async {
    final store = _TestSessionStore(failClearSession: true)
      ..saveAccessToken('access-token');
    await store.saveRefreshToken('refresh-token');
    final tokenRefresher = _TestTokenRefresher(failInvalidate: true);
    final authenticator = _TestAuthenticator(failSignOut: true);
    var accountDeleted = false;
    var pendingBehaviorEventsCleared = false;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      accountDeleted =
          request.method == ApiHttpMethod.delete.value &&
          request.uri.path == '/api/me';
      request.response.statusCode = HttpStatus.noContent;
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
      tokenRefresher: tokenRefresher,
      clearPendingBehaviorEvents: () async {
        pendingBehaviorEventsCleared = true;
      },
    );

    await repository.deleteAccount();

    expect(accountDeleted, isTrue);
    expect(tokenRefresher.invalidateCalled, isTrue);
    expect(store.clearSessionCalled, isTrue);
    expect(store.accessToken, isNull);
    expect(authenticator.signOutCalled, isTrue);
    expect(pendingBehaviorEventsCleared, isTrue);
    expect(store.resetDeviceIdCount, 1);
  });

  test('회원 탈퇴 실패 시 세션을 유지하고 같은 요청을 재시도할 수 있다', () async {
    final store = _TestSessionStore()..saveAccessToken('access-token');
    await store.saveRefreshToken('refresh-token');
    final tokenRefresher = _TestTokenRefresher();
    final authenticator = _TestAuthenticator();
    var requestCount = 0;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestCount += 1;
      request.response.headers.contentType = ContentType.json;
      if (requestCount == 1) {
        request.response.statusCode = HttpStatus.internalServerError;
        request.response.write(jsonEncode({'message': '회원 탈퇴에 실패했습니다.'}));
      } else {
        request.response.statusCode = HttpStatus.noContent;
      }
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
      tokenRefresher: tokenRefresher,
    );

    await expectLater(
      repository.deleteAccount(),
      throwsA(isA<AuthException>()),
    );

    expect(store.accessToken, 'access-token');
    expect(await store.readRefreshToken(), 'refresh-token');
    expect(tokenRefresher.invalidateCalled, isFalse);
    expect(store.clearSessionCalled, isFalse);
    expect(authenticator.signOutCalled, isFalse);
    expect(store.resetDeviceIdCount, 0);

    await repository.deleteAccount();

    expect(requestCount, 2);
    expect(tokenRefresher.invalidateCalled, isTrue);
    expect(store.clearSessionCalled, isTrue);
    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
    expect(authenticator.signOutCalled, isTrue);
    expect(store.resetDeviceIdCount, 1);
  });

  test('회원 탈퇴 후 다음 로그인에는 새 Device ID를 전달한다', () async {
    final store = _TestSessionStore(resetDeviceIdValue: 'device-2')
      ..saveAccessToken('access-token');
    final authenticator = _TestAuthenticator(
      account: const SsoAccount(
        provider: AuthProvider.google,
        externalId: 'external-1',
        email: 'user@example.com',
        idToken: 'id-token',
      ),
    );
    String? loginDeviceId;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      request.response.headers.contentType = ContentType.json;
      if (request.method == ApiHttpMethod.delete.value) {
        request.response.statusCode = HttpStatus.noContent;
      } else {
        final body =
            jsonDecode(await utf8.decoder.bind(request).join())
                as Map<String, Object?>;
        loginDeviceId = body['deviceId'] as String?;
        request.response.write(jsonEncode({'registered': false}));
      }
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: authenticator,
      deviceId: 'device-1',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
      tokenRefresher: _TestTokenRefresher(),
    );

    await repository.deleteAccount();
    await repository.signInWithProvider(AuthProvider.google);

    expect(loginDeviceId, 'device-2');
  });

  test('이력 활용 동의를 철회하면 PUT 요청 후 미전송 이벤트를 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    var pendingEventsCleared = false;
    String? requestMethod;
    Map<String, Object?>? requestBody;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestMethod = request.method;
      requestBody =
          jsonDecode(await utf8.decoder.bind(request).join())
              as Map<String, Object?>;
      request.response.headers.contentType = ContentType.json;
      request.response.write(
        jsonEncode({
          'consented': false,
          'policyVersion': 'privacy-v1',
          'currentPolicyVersion': 'privacy-v1',
          'withdrawnAt': '2026-08-03T00:00:00Z',
          'updatedAt': '2026-08-03T00:00:00Z',
        }),
      );
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: _TestAuthenticator(),
      deviceId: 'device-1',
      platform: 'android',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: store,
      clearPendingBehaviorEvents: () async {
        pendingEventsCleared = true;
      },
    );

    final result = await repository.updateHistoryUsageConsent(consented: false);

    expect(result.consented, isFalse);
    expect(requestMethod, 'PUT');
    expect(requestBody, {'consented': false, 'policyVersion': null});
    expect(pendingEventsCleared, isTrue);
  });

  test('Google 프로필 동의 시 People API 값을 프로필에 저장한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    Map<String, Object?>? requestBody;
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      requestBody =
          jsonDecode(await utf8.decoder.bind(request).join())
              as Map<String, Object?>;
      request.response.headers.contentType = ContentType.json;
      request.response.write(jsonEncode({'gender': 'F', 'birthYear': 1995}));
      await request.response.close();
    });
    final repository = _repository(store, 'http://127.0.0.1:${server.port}');

    final profile = await repository.applyGoogleProfileConsent(
      currentProfile: const UserProfile.signedIn(),
      agreed: true,
    );

    expect(requestBody, {'gender': 'F', 'birthYear': 1995});
    expect(profile.gender, 'F');
    expect(profile.birthYear, 1995);
  });

  test('Google 프로필 동의 철회 시 성별과 출생연도를 삭제한다', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    final repository = _repository(store, 'http://127.0.0.1:1');

    final profile = await repository.applyGoogleProfileConsent(
      currentProfile: const UserProfile.signedIn(
        name: '민지',
        gender: 'F',
        birthYear: 1995,
      ),
      agreed: false,
    );

    expect(profile.gender, isNull);
    expect(profile.birthYear, isNull);
  });
}

ApiAuthRepository _repository(AuthSessionStore store, String baseUrl) {
  return ApiAuthRepository(
    authenticator: _TestAuthenticator(),
    deviceId: 'device-1',
    platform: 'android',
    apiConfig: ApiConfig(baseUrl: baseUrl),
    sessionStore: store,
  );
}

class _TestSessionStore extends MemoryAuthSessionStore {
  _TestSessionStore({
    this.failReadRefreshToken = false,
    this.failSaveSession = false,
    this.failClearSession = false,
    this.resetDeviceIdValue,
  });

  final bool failReadRefreshToken;
  final bool failSaveSession;
  final bool failClearSession;
  final String? resetDeviceIdValue;
  bool clearSessionCalled = false;
  int resetDeviceIdCount = 0;

  @override
  Future<String?> readRefreshToken() {
    if (failReadRefreshToken) {
      throw _storageException(SessionStorageOperation.read);
    }
    return super.readRefreshToken();
  }

  @override
  Future<void> clearSession() async {
    clearSessionCalled = true;
    if (!failClearSession) {
      return super.clearSession();
    }
    clearAccessToken();
    throw _storageException(SessionStorageOperation.delete);
  }

  @override
  Future<void> saveSession({
    required String accessToken,
    required String refreshToken,
  }) async {
    if (!failSaveSession) {
      return super.saveSession(
        accessToken: accessToken,
        refreshToken: refreshToken,
      );
    }
    await super.clearSession();
    throw _storageException(SessionStorageOperation.write);
  }

  @override
  Future<String> resetDeviceId() async {
    resetDeviceIdCount += 1;
    final value = resetDeviceIdValue;
    if (value != null) {
      return value;
    }
    return super.resetDeviceId();
  }

  SessionStorageException _storageException(
    SessionStorageOperation operation,
  ) => SessionStorageException(
    operation,
    StateError('secure storage unavailable'),
    StackTrace.current,
  );
}

class _TestTokenRefresher implements AuthTokenRefresher {
  _TestTokenRefresher({this.failInvalidate = false});

  final bool failInvalidate;
  bool invalidateCalled = false;

  @override
  Future<void> invalidate() async {
    invalidateCalled = true;
    if (failInvalidate) {
      throw StateError('refresh invalidation failed');
    }
  }

  @override
  Future<bool> refresh() async => false;
}

class _FailingApiClient implements ApiClient {
  _FailingApiClient(this.error);

  final Object error;

  @override
  Future<ApiResponse> send(ApiRequest request) async => throw error;
}

class _TestAuthenticator implements SsoAuthenticator {
  _TestAuthenticator({this.account, this.failSignOut = false});

  final SsoAccount? account;
  final bool failSignOut;
  bool signOutCalled = false;

  @override
  Future<GoogleProfileData> requestGoogleProfileData() async =>
      const GoogleProfileData(gender: 'F', birthYear: 1995);

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) {
    final result = account;
    if (result == null) {
      throw UnsupportedError('이 테스트에서는 SSO 인증기를 사용하지 않습니다.');
    }
    return Future.value(result);
  }

  @override
  Future<void> signOut() async {
    signOutCalled = true;
    if (failSignOut) {
      throw StateError('SSO sign-out failed');
    }
  }
}

class _CountingAuthenticator extends _TestAuthenticator {
  _CountingAuthenticator({required SsoAccount account})
    : super(account: account);

  int authenticateCount = 0;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) {
    authenticateCount += 1;
    return super.authenticate(provider);
  }
}

class _NullAuthenticator implements SsoAuthenticator {
  int authenticateCount = 0;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    authenticateCount += 1;
    return null;
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() async =>
      throw UnsupportedError('이 테스트에서는 Google 프로필을 사용하지 않습니다.');

  @override
  Future<void> signOut() async {}
}
