import 'package:flutter/services.dart';
import 'package:flutter_secure_storage_platform_interface/flutter_secure_storage_platform_interface.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';

void main() {
  test('Refresh Token 삭제 실패 시 tombstone이 자동 복원을 차단한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.refresh_token': 'refresh-token'},
      failRefreshTokenDelete: true,
    );
    FlutterSecureStoragePlatform.instance = platform;
    final store = SecureAuthSessionStore()..saveAccessToken('access-token');

    await expectLater(
      store.clearSession(),
      throwsA(
        isA<SessionStorageException>().having(
          (exception) => exception.operation,
          'operation',
          SessionStorageOperation.delete,
        ),
      ),
    );

    expect(store.accessToken, isNull);
    expect(await store.readRefreshToken(), isNull);
    expect(platform.values['auth.refresh_token'], 'refresh-token');
    expect(platform.values['auth.session_invalidated'], 'true');
  });

  test('tombstone 기록 실패 시에도 Refresh Token 삭제를 시도한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.refresh_token': 'refresh-token'},
      failInvalidatedMarkerWrite: true,
    );
    FlutterSecureStoragePlatform.instance = platform;
    final store = SecureAuthSessionStore()..saveAccessToken('access-token');

    await expectLater(
      store.clearSession(),
      throwsA(
        isA<SessionStorageException>().having(
          (exception) => exception.operation,
          'operation',
          SessionStorageOperation.write,
        ),
      ),
    );

    expect(store.accessToken, isNull);
    expect(platform.refreshTokenDeleteAttempts, 1);
    expect(platform.values['auth.refresh_token'], isNull);
  });

  test('tombstone 기록과 Refresh Token 삭제가 모두 실패해도 삭제를 시도한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.refresh_token': 'refresh-token'},
      failInvalidatedMarkerWrite: true,
      failRefreshTokenDelete: true,
    );
    FlutterSecureStoragePlatform.instance = platform;
    final store = SecureAuthSessionStore()..saveAccessToken('access-token');

    await expectLater(
      store.clearSession(),
      throwsA(
        isA<SessionStorageException>().having(
          (exception) => exception.operation,
          'first operation',
          SessionStorageOperation.write,
        ),
      ),
    );

    expect(store.accessToken, isNull);
    expect(platform.refreshTokenDeleteAttempts, 1);
    expect(platform.values['auth.refresh_token'], 'refresh-token');
  });
}

class _TestSecureStoragePlatform extends FlutterSecureStoragePlatform {
  _TestSecureStoragePlatform({
    required Map<String, String> values,
    this.failInvalidatedMarkerWrite = false,
    this.failRefreshTokenDelete = false,
  }) : values = Map.of(values);

  final Map<String, String> values;
  final bool failInvalidatedMarkerWrite;
  final bool failRefreshTokenDelete;
  int refreshTokenDeleteAttempts = 0;

  @override
  Future<String?> read({
    required String key,
    required Map<String, String> options,
  }) async => values[key];

  @override
  Future<void> write({
    required String key,
    required String value,
    required Map<String, String> options,
  }) async {
    if (failInvalidatedMarkerWrite && key == 'auth.session_invalidated') {
      throw PlatformException(code: 'write_failed');
    }
    values[key] = value;
  }

  @override
  Future<void> delete({
    required String key,
    required Map<String, String> options,
  }) async {
    if (key == 'auth.refresh_token') {
      refreshTokenDeleteAttempts += 1;
      if (failRefreshTokenDelete) {
        throw PlatformException(code: 'delete_failed');
      }
    }
    values.remove(key);
  }

  @override
  Future<bool> containsKey({
    required String key,
    required Map<String, String> options,
  }) async => values.containsKey(key);

  @override
  Future<Map<String, String>> readAll({
    required Map<String, String> options,
  }) async => Map.of(values);

  @override
  Future<void> deleteAll({required Map<String, String> options}) async =>
      values.clear();
}
