import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/app_client_metadata.dart';
import 'package:recommend_food_app/services/app_update_service.dart';
import 'package:recommend_food_app/services/app_version_signals.dart';
import 'package:recommend_food_app/widgets/app_version_gate.dart';

void main() {
  testWidgets('정책 API 미배포는 네트워크 오류와 구분하고 초기화 차단 유지', (tester) async {
    var available = false;
    var starts = 0;
    await _show(
      tester,
      _Service(() async {
        if (!available) throw const AppVersionPolicyException(404);
        return null;
      }),
      onStart: () => starts++,
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('HTTP 404'), findsOneWidget);
    expect(find.textContaining('새 Backend 코드'), findsOneWidget);
    expect(starts, 0);
    available = true;
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(starts, 1);
  });

  testWidgets('패키지 초기화가 지연되면 5초 뒤 재시도 화면', (tester) async {
    final pending = Completer<AppUpdateService>();
    await tester.pumpWidget(
      AppVersionGate(
        createService: () => pending.future,
        builder: (_) => const MaterialApp(home: Text('추천 화면')),
      ),
    );
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('추천 화면'), findsNothing);
    expect(find.text('다시 시도'), findsOneWidget);
    pending.complete(_Service(() async => null));
    await tester.pumpAndSettle();
    expect(find.text('다시 시도'), findsOneWidget);
  });

  testWidgets('최초 정책 확인 전 로그인 앱 생성 금지, 정상 확인 뒤 한 번 생성', (tester) async {
    final pending = Completer<AppUpdate?>();
    var starts = 0;
    await _show(
      tester,
      _Service(() => pending.future),
      onStart: () => starts++,
    );
    expect(starts, 0);
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    pending.complete(null);
    await tester.pumpAndSettle();
    expect(starts, 1);
    expect(find.text('추천 화면'), findsOneWidget);
  });

  testWidgets('필수 업데이트면 최초 로그인 앱 생성 없이 차단', (tester) async {
    var starts = 0;
    await _show(
      tester,
      _Service(() async => _update(required: true)),
      onStart: () => starts++,
    );
    await tester.pumpAndSettle();
    expect(starts, 0);
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
    expect(find.text('나중에'), findsNothing);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(starts, 0);
  });

  testWidgets('선택 업데이트를 보류한 뒤 같은 버전은 복귀 시 재안내 생략', (tester) async {
    final service = _Service(() async => _update());
    await _show(tester, service);
    await tester.pumpAndSettle();
    await tester.tap(find.text('나중에'));
    await tester.pumpAndSettle();
    await _resume(tester);
    expect(service.calls, 2);
    expect(find.text('새 버전이 있어요'), findsNothing);
    expect(find.text('추천 화면'), findsOneWidget);
  });

  testWidgets('복귀 시 강제로 바뀐 정책은 보류 이력과 무관하게 전체 앱 차단', (tester) async {
    var required = false;
    var starts = 0;
    final service = _Service(() async => _update(required: required));
    await _show(tester, service, onStart: () => starts++);
    await tester.pumpAndSettle();
    await tester.tap(find.text('나중에'));
    await tester.pumpAndSettle();
    required = true;
    await _resume(tester);
    expect(starts, 1);
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
  });

  testWidgets('실행 중 426 수신 시 정책 재조회 후 차단', (tester) async {
    var required = false;
    final service = _Service(
      () async => required ? _update(required: true) : null,
    );
    await _show(tester, service);
    await tester.pumpAndSettle();
    required = true;
    AppVersionSignals.rejectedRequests.value++;
    await tester.pumpAndSettle();
    expect(service.calls, 2);
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
  });

  testWidgets('확인 중 426 발생 시 오래된 응답으로 초기화를 시작하지 않음', (tester) async {
    final pending = Completer<AppUpdate?>();
    var calls = 0;
    var starts = 0;
    final service = _Service(
      () =>
          ++calls == 1 ? pending.future : Future.value(_update(required: true)),
    );
    await _show(tester, service, onStart: () => starts++);
    AppVersionSignals.rejectedRequests.value++;
    AppVersionSignals.rejectedRequests.value++;
    pending.complete(null);
    await tester.pumpAndSettle();
    expect(service.calls, 2);
    expect(starts, 0);
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
  });

  testWidgets('초기 정책 조회 실패는 재시도 전까지 앱 생성 금지', (tester) async {
    var fail = true;
    var starts = 0;
    await _show(
      tester,
      _Service(() async {
        if (fail) throw const FormatException('unavailable');
        return null;
      }),
      onStart: () => starts++,
    );
    await tester.pumpAndSettle();
    expect(starts, 0);
    expect(find.textContaining('앱 버전 정보를 확인할 수 없습니다'), findsOneWidget);
    fail = false;
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(starts, 1);
  });

  testWidgets('필수 상태의 네트워크 실패는 제한 유지, 정책 롤백 확인 후 해제', (tester) async {
    var step = 0;
    final service = _Service(() async {
      if (step == 1) throw const FormatException('offline');
      return step == 0 ? _update(required: true) : null;
    });
    await _show(tester, service);
    await tester.pumpAndSettle();
    step = 1;
    await tester.tap(find.text('업데이트 확인'));
    await tester.pumpAndSettle();
    expect(find.text('업데이트가 필요해요'), findsOneWidget);
    expect(find.text('추천 화면'), findsNothing);
    step = 2;
    await tester.tap(find.text('업데이트 확인'));
    await tester.pumpAndSettle();
    expect(find.text('추천 화면'), findsOneWidget);
  });

  testWidgets('서비스 생성 실패 후 재시도와 조회 중 중복 복귀 무시', (tester) async {
    var creates = 0;
    final pending = Completer<AppUpdate?>();
    final service = _Service(() => pending.future);
    await tester.pumpWidget(
      AppVersionGate(
        createService: () async {
          if (++creates == 1) throw StateError('metadata unavailable');
          return service;
        },
        builder: (_) => const MaterialApp(home: Text('추천 화면')),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('다시 시도'));
    await tester.pump();
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    expect(service.calls, 1);
    pending.complete(null);
    await tester.pumpAndSettle();
    expect(creates, 2);
  });

  for (final fail in [false, true]) {
    testWidgets('조회 중 제거 후 결과와 오류 무시 $fail', (tester) async {
      final pending = Completer<AppUpdate?>();
      await _show(tester, _Service(() => pending.future));
      await tester.pumpWidget(const MaterialApp(home: Text('종료')));
      if (fail) {
        pending.completeError(StateError('offline'));
      } else {
        pending.complete(null);
      }
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('데스크톱에서는 모바일 정책 확인 생략', (tester) async {
    await tester.pumpWidget(
      AppVersionGate(builder: (_) => const MaterialApp(home: Text('데스크톱'))),
    );
    await tester.pumpAndSettle();
    expect(find.text('데스크톱'), findsOneWidget);
    AppVersionSignals.rejectedRequests.value++;
    await _resume(tester);
    expect(find.text('데스크톱'), findsOneWidget);
  });
}

AppUpdate _update({bool required = false}) => AppUpdate(
  version: '1.1.0',
  storeUrl: Uri.parse('https://apps.apple.com/kr/app/id123'),
  isRequired: required,
);

Future<void> _show(
  WidgetTester tester,
  _Service service, {
  VoidCallback? onStart,
}) async {
  await tester.pumpWidget(
    AppVersionGate(
      createService: () async => service,
      builder: (_) {
        onStart?.call();
        return const MaterialApp(home: Text('추천 화면'));
      },
    ),
  );
  await tester.pump();
}

Future<void> _resume(WidgetTester tester) async {
  tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
  tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
  await tester.pumpAndSettle();
}

class _Service extends AppUpdateService {
  _Service(this.respond)
    : super(
        metadata: const AppClientMetadata(platform: 'ios', version: '1.0.1'),
      );
  final Future<AppUpdate?> Function() respond;
  int calls = 0;
  @override
  Future<AppUpdate?> checkForUpdate() {
    calls++;
    return respond();
  }
}
