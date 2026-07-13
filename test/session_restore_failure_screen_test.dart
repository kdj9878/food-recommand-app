import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/screens/session_restore_failure_screen.dart';

void main() {
  testWidgets('복원 재시도는 완료되기 전까지 한 번만 실행한다', (tester) async {
    final retryCompleted = Completer<void>();
    var retryCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: SessionRestoreFailureScreen(
          message: '복원 실패',
          onRetry: () {
            retryCount++;
            return retryCompleted.future;
          },
        ),
      ),
    );

    await tester.tap(find.text('다시 시도'));
    await tester.tap(find.byType(FilledButton));
    await tester.pump();

    expect(retryCount, 1);
    expect(find.text('복원 중...'), findsOneWidget);

    retryCompleted.complete();
    await tester.pump();
    expect(find.text('다시 시도'), findsOneWidget);
  });
}
