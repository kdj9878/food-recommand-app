import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/crash_diagnostics_test_action.dart';

void main() {
  for (final internal in [true, false]) {
    test('테스트 표식 저장 완료 후에만 충돌: internal=$internal', () async {
      final saved = Completer<void>();
      final calls = <String>[];
      final action = CrashDiagnosticsTestAction(
        setCustomKey: (key, value) async {
          calls.add('$key=$value');
          await saved.future;
        },
        crash: () async => calls.add('crash'),
      );
      final pending = action.run(internalTest: internal);
      expect(calls, [
        'test_scenario=${internal ? 'manual_upload_migration' : 'development_crash_test'}',
      ]);
      saved.complete();
      await pending;
      expect(calls.last, 'crash');
    });
  }

  test('표식 저장 실패 시 강제 충돌 없이 오류 전달', () async {
    var crashed = false;
    final action = CrashDiagnosticsTestAction(
      setCustomKey: (_, _) async => throw StateError('write failed'),
      crash: () async {
        crashed = true;
      },
    );
    await expectLater(action.run(internalTest: true), throwsStateError);
    expect(crashed, false);
  });
}
