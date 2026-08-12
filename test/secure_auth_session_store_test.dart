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

  test('저장된 Device ID가 있으면 그대로 반환한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.device_id': 'stored-device-id'},
    );
    FlutterSecureStoragePlatform.instance = platform;

    final deviceId = await SecureAuthSessionStore().getOrCreateDeviceId();

    expect(deviceId, 'stored-device-id');
  });

  test('Device ID 읽기 실패를 저장소 예외로 전달한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {},
      failDeviceIdRead: true,
    );
    FlutterSecureStoragePlatform.instance = platform;

    await expectLater(
      SecureAuthSessionStore().getOrCreateDeviceId(),
      throwsA(
        isA<DeviceIdStorageException>().having(
          (exception) => exception.operation,
          'operation',
          SessionStorageOperation.read,
        ),
      ),
    );
  });

  test('Device ID 쓰기 실패 시 임시 ID를 반환하지 않고 저장소 예외를 전달한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {},
      failDeviceIdWrite: true,
    );
    FlutterSecureStoragePlatform.instance = platform;

    await expectLater(
      SecureAuthSessionStore().getOrCreateDeviceId(),
      throwsA(
        isA<DeviceIdStorageException>().having(
          (exception) => exception.operation,
          'operation',
          SessionStorageOperation.write,
        ),
      ),
    );
    expect(platform.values['auth.device_id'], isNull);
  });

  test('Device ID 초기화 시 기존 값을 삭제하고 새 값을 저장한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.device_id': 'old-device-id'},
    );
    FlutterSecureStoragePlatform.instance = platform;

    final deviceId = await SecureAuthSessionStore().resetDeviceId();

    expect(deviceId, isNot('old-device-id'));
    expect(platform.values['auth.device_id'], deviceId);
  });

  test('인증 세션 삭제 시 Device ID는 유지한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {
        'auth.refresh_token': 'refresh-token',
        'auth.device_id': 'device-id',
      },
    );
    FlutterSecureStoragePlatform.instance = platform;

    await SecureAuthSessionStore().clearSession();

    expect(platform.values['auth.refresh_token'], isNull);
    expect(platform.values['auth.device_id'], 'device-id');
  });

  test('Device ID 삭제 실패 시 새 값을 생성하지 않고 저장소 예외를 전달한다', () async {
    final platform = _TestSecureStoragePlatform(
      values: {'auth.device_id': 'old-device-id'},
      failDeviceIdDelete: true,
    );
    FlutterSecureStoragePlatform.instance = platform;

    await expectLater(
      SecureAuthSessionStore().resetDeviceId(),
      throwsA(
        isA<DeviceIdStorageException>().having(
          (exception) => exception.operation,
          'operation',
          SessionStorageOperation.delete,
        ),
      ),
    );
    expect(platform.values['auth.device_id'], 'old-device-id');
  });
}

class _TestSecureStoragePlatform extends FlutterSecureStoragePlatform {
  _TestSecureStoragePlatform({
    required Map<String, String> values,
    this.failInvalidatedMarkerWrite = false,
    this.failRefreshTokenDelete = false,
    this.failDeviceIdRead = false,
    this.failDeviceIdWrite = false,
    this.failDeviceIdDelete = false,
  }) : values = Map.of(values);

  final Map<String, String> values;
  final bool failInvalidatedMarkerWrite;
  final bool failRefreshTokenDelete;
  final bool failDeviceIdRead;
  final bool failDeviceIdWrite;
  final bool failDeviceIdDelete;
  int refreshTokenDeleteAttempts = 0;

  @override
  Future<String?> read({
    required String key,
    required Map<String, String> options,
  }) async {
    if (failDeviceIdRead && key == 'auth.device_id') {
      throw PlatformException(code: 'read_failed');
    }
    return values[key];
  }

  @override
  Future<void> write({
    required String key,
    required String value,
    required Map<String, String> options,
  }) async {
    if (failInvalidatedMarkerWrite && key == 'auth.session_invalidated') {
      throw PlatformException(code: 'write_failed');
    }
    if (failDeviceIdWrite && key == 'auth.device_id') {
      throw PlatformException(code: 'write_failed');
    }
    values[key] = value;
  }

  @override
  Future<void> delete({
    required String key,
    required Map<String, String> options,
  }) async {
    if (failDeviceIdDelete && key == 'auth.device_id') {
      throw PlatformException(code: 'delete_failed');
    }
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
