import 'dart:async';

import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/types.dart';

final class LanguageTestPreferences extends InMemorySharedPreferencesAsync {
  LanguageTestPreferences() : super.empty();

  bool failRead = false;
  bool failWrite = false;
  bool failRemove = false;
  Completer<void>? pendingWrite;
  Completer<void>? pendingRead;

  @override
  Future<String?> getString(
    String key,
    SharedPreferencesOptions options,
  ) async {
    if (pendingRead != null) await pendingRead!.future;
    if (failRead) throw StateError('read failed');
    return super.getString(key, options);
  }

  @override
  Future<bool> setString(
    String key,
    String value,
    SharedPreferencesOptions options,
  ) async {
    if (pendingWrite != null) await pendingWrite!.future;
    if (failWrite) throw StateError('write failed');
    return super.setString(key, value, options);
  }

  @override
  Future<bool> clear(
    ClearPreferencesParameters parameters,
    SharedPreferencesOptions options,
  ) {
    if (failRemove) throw StateError('remove failed');
    return super.clear(parameters, options);
  }
}
