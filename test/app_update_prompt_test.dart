import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/app_update_service.dart';
import 'package:recommend_food_app/widgets/app_update_prompt.dart';

void main() {
  testWidgets('선택 업데이트는 나중에 선택 가능', (tester) async {
    var dismissed = false;
    await _show(tester, onLater: () => dismissed = true);
    expect(find.text('새 버전이 있어요'), findsOneWidget);
    await tester.tap(find.text('나중에'));
    expect(dismissed, isTrue);
  });

  testWidgets('필수 업데이트는 뒤로 가기와 스토어 이동 성공으로 해제되지 않음', (tester) async {
    var dismissed = false;
    var retried = false;
    await _show(
      tester,
      required: true,
      onLater: () => dismissed = true,
      onRetry: () => retried = true,
      openStore: (_) async => true,
    );
    expect(find.text('나중에'), findsNothing);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    await tester.tap(find.text('업데이트'));
    await tester.pumpAndSettle();
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
    expect(dismissed, isFalse);
    await tester.tap(find.text('업데이트 확인'));
    expect(retried, isTrue);
  });

  testWidgets('업데이트 선택 시 스토어 이동, 중복 클릭 방지', (tester) async {
    final opening = Completer<bool>();
    final urls = <Uri>[];
    var dismissed = false;
    await _show(
      tester,
      onLater: () => dismissed = true,
      openStore: (url) {
        urls.add(url);
        return opening.future;
      },
    );
    await tester.tap(find.text('업데이트'));
    await tester.pump();
    expect(
      tester.widget<FilledButton>(find.byType(FilledButton)).onPressed,
      isNull,
    );
    expect(urls.single.toString(), 'https://apps.apple.com/kr/app/id123');
    opening.complete(true);
    await tester.pumpAndSettle();
    expect(dismissed, isTrue);
  });

  for (final throwsError in [false, true]) {
    testWidgets('스토어 이동 실패 후 재시도 (예외: $throwsError)', (tester) async {
      var calls = 0;
      await _show(
        tester,
        openStore: (_) async {
          calls++;
          if (calls > 1) return true;
          if (throwsError) throw StateError('no store');
          return false;
        },
      );
      await tester.tap(find.text('업데이트'));
      await tester.pumpAndSettle();
      expect(find.textContaining('스토어를 열 수 없습니다'), findsOneWidget);
      await tester.tap(find.text('업데이트'));
      await tester.pumpAndSettle();
      expect(calls, 2);
    });
  }

  testWidgets('기본 스토어 실행은 외부 앱 요청', (tester) async {
    const channel = MethodChannel('plugins.flutter.io/url_launcher');
    final calls = <MethodCall>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      calls.add(call);
      return true;
    });
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        channel,
        null,
      ),
    );
    await _show(tester);
    await tester.tap(find.text('업데이트'));
    await tester.pumpAndSettle();
    expect(calls.single.method, 'launch');
    expect(calls.single.arguments['useSafariVC'], isFalse);
    expect(calls.single.arguments['useWebView'], isFalse);
  });

  testWidgets('스토어 이동 중 위젯 제거 후 결과 무시', (tester) async {
    final opening = Completer<bool>();
    await _show(tester, openStore: (_) => opening.future);
    await tester.tap(find.text('업데이트'));
    await tester.pump();
    await tester.pumpWidget(const MaterialApp(home: Text('다른 화면')));
    opening.complete(false);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}

Future<void> _show(
  WidgetTester tester, {
  bool required = false,
  VoidCallback? onLater,
  VoidCallback? onRetry,
  Future<bool> Function(Uri)? openStore,
}) async {
  await tester.pumpWidget(
    MaterialApp(
      home: AppUpdatePrompt(
        update: AppUpdate(
          version: '1.1.0',
          storeUrl: Uri.parse('https://apps.apple.com/kr/app/id123'),
          isRequired: required,
        ),
        onLater: onLater,
        onRetry: onRetry,
        openStore: openStore,
      ),
    ),
  );
  await tester.pumpAndSettle();
}
