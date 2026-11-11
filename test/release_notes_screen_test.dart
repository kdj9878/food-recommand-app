import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/app_client_metadata.dart';
import 'package:recommend_food_app/models/release_note.dart';
import 'package:recommend_food_app/repositories/release_notes_repository.dart';
import 'package:recommend_food_app/screens/profile_menu_screen.dart';
import 'package:recommend_food_app/screens/release_notes_screen.dart';
import 'package:recommend_food_app/screens/food_recommendation_screen.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/models/user_profile.dart';

import 'helpers/test_food_repository.dart';

ReleaseNote _note(int id, {String? version}) => ReleaseNote(
  id: id,
  title: '업데이트 $id',
  appVersion: version,
  publishedAt: DateTime.parse('2026-11-11T15:00:00Z'),
  changes: [ReleaseChange(category: 'FOOD', description: '음식 추가 $id')],
);

void main() {
  for (final loggedIn in [false, true]) {
    testWidgets('추천 메뉴에서 업데이트 화면으로 이동: 로그인=$loggedIn', (tester) async {
      final repository = _Repository()
        ..handler = (_) async => ReleaseNotesPage(items: [_note(1)]);
      await tester.pumpWidget(
        MaterialApp(
          home: FoodRecommendationScreen(
            foodRepository: TestFoodRepository(),
            authRepository: const MockAuthRepository(),
            userProfile: UserProfile(isLoggedIn: loggedIn),
            releaseNotesRepository: repository,
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip(loggedIn ? '프로필 메뉴' : '메뉴'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('업데이트 내역'));
      await tester.pumpAndSettle();
      expect(find.byType(ReleaseNotesScreen), findsOneWidget);
      expect(repository.cursors, [null]);
      await tester.pageBack();
      await tester.pumpAndSettle();
      expect(find.text('업데이트 내역').hitTestable(), findsOneWidget);
      expect(find.text('설정'), loggedIn ? findsOneWidget : findsNothing);
      if (!loggedIn) {
        expect(find.text('설정'), findsNothing);
        expect(find.text('로그아웃'), findsNothing);
        expect(find.text('로그인'), findsNothing);
      }
    });
  }

  testWidgets('설정 바로 아래 메뉴로 진입 후 뒤로 가면 메뉴 복귀', (tester) async {
    final repository = _Repository()
      ..handler = (_) async => const ReleaseNotesPage(items: []);
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => ProfileMenuScreen(
            userProfile: const UserProfile.signedIn(),
            onSettingsPressed: () {},
            onLogoutPressed: () {},
            onReleaseNotesPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => ReleaseNotesScreen(repository: repository),
              ),
            ),
          ),
        ),
      ),
    );
    expect(
      tester.getTopLeft(find.text('설정')).dy,
      lessThan(tester.getTopLeft(find.text('업데이트 내역')).dy),
    );
    expect(
      tester.getTopLeft(find.text('업데이트 내역')).dy,
      lessThan(tester.getTopLeft(find.text('로그아웃')).dy),
    );
    await tester.tap(find.text('업데이트 내역'));
    await tester.pumpAndSettle();
    expect(find.text('아직 등록된 업데이트 내역이 없어요.'), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('설정'), findsOneWidget);
  });

  testWidgets('초기 접힘, 여러 내역 펼침과 다시 접기, 한국 공개 날짜 표시', (tester) async {
    AppClientMetadata.current = const AppClientMetadata(
      platform: 'ios',
      version: '1.0.2',
    );
    addTearDown(() => AppClientMetadata.current = null);
    final repository = _Repository()
      ..handler = (_) async => ReleaseNotesPage(
        items: [
          _note(2, version: '1.0.3'),
          _note(1),
        ],
      );
    await tester.pumpWidget(
      MaterialApp(home: ReleaseNotesScreen(repository: repository)),
    );
    await tester.pumpAndSettle();
    expect(find.text('현재 앱 버전 1.0.2'), findsOneWidget);
    expect(find.textContaining('내역 공개일 2026.11.12'), findsNWidgets(2));
    expect(find.text('[음식] 음식 추가 2'), findsNothing);
    expect(find.text('[음식] 음식 추가 1'), findsNothing);
    await tester.tap(find.text('v1.0.3'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('서비스 업데이트'));
    await tester.pumpAndSettle();
    expect(find.text('[음식] 음식 추가 2'), findsOneWidget);
    expect(find.text('[음식] 음식 추가 1'), findsOneWidget);
    await tester.tap(find.text('v1.0.3'));
    await tester.pumpAndSettle();
    expect(find.text('[음식] 음식 추가 2'), findsNothing);
    expect(find.text('[음식] 음식 추가 1'), findsOneWidget);
  });

  testWidgets('첫 조회 실패 후 재시도, 로딩 중 표시, 오류 원문 미노출', (tester) async {
    final pending = Completer<ReleaseNotesPage>();
    final repository = _Repository()..handler = (_) => pending.future;
    await tester.pumpWidget(
      MaterialApp(home: ReleaseNotesScreen(repository: repository)),
    );
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    pending.completeError(StateError('internal-sensitive-reason'));
    await tester.pumpAndSettle();
    expect(find.textContaining('internal-sensitive-reason'), findsNothing);
    expect(find.text('다시 시도'), findsOneWidget);
    repository.handler = (_) async => const ReleaseNotesPage(items: []);
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(find.text('아직 등록된 업데이트 내역이 없어요.'), findsOneWidget);
    expect(repository.cursors, [null, null]);
  });

  testWidgets('추가 조회 실패 시 목록과 펼침 유지, 같은 커서 재시도와 중복 제거', (tester) async {
    final repository = _Repository()
      ..handler = (_) async =>
          ReleaseNotesPage(items: [_note(2)], nextCursor: 'next');
    await tester.pumpWidget(
      MaterialApp(home: ReleaseNotesScreen(repository: repository)),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('서비스 업데이트'));
    await tester.pumpAndSettle();
    final pending = Completer<ReleaseNotesPage>();
    repository.handler = (_) => pending.future;
    await tester.tap(find.text('이전 업데이트 더 보기'));
    await tester.tap(find.text('이전 업데이트 더 보기'));
    await tester.pump();
    expect(repository.cursors, [null, 'next']);
    pending.completeError(Exception('offline'));
    await tester.pumpAndSettle();
    expect(find.text('[음식] 음식 추가 2'), findsOneWidget);
    repository.handler = (_) async =>
        ReleaseNotesPage(items: [_note(2), _note(1)]);
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(repository.cursors, [null, 'next', 'next']);
    expect(find.byType(ExpansionTile), findsNWidgets(2));
    expect(find.text('[음식] 음식 추가 2'), findsOneWidget);
    expect(find.text('[음식] 음식 추가 1'), findsNothing);
    expect(find.text('이전 업데이트 더 보기'), findsNothing);
  });

  for (final fails in [false, true]) {
    testWidgets('조회 중 화면 종료 후 완료 무시: 오류=$fails', (tester) async {
      final pending = Completer<ReleaseNotesPage>();
      final repository = _Repository()..handler = (_) => pending.future;
      await tester.pumpWidget(
        MaterialApp(home: ReleaseNotesScreen(repository: repository)),
      );
      await tester.pumpWidget(const SizedBox());
      if (fails) {
        pending.completeError(Exception('offline'));
      } else {
        pending.complete(const ReleaseNotesPage(items: []));
      }
      await tester.pump();
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('좁은 화면과 큰 글자에서 긴 변경 내용 표시', (tester) async {
    tester.view.physicalSize = const Size(320, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final repository = _Repository()
      ..handler = (_) async => ReleaseNotesPage(
        items: [
          ReleaseNote(
            id: 1,
            title: '사용하기 더 편리해졌어요 ' * 8,
            publishedAt: DateTime.parse('2026-11-12T00:00:00Z'),
            changes: [
              ReleaseChange(category: 'SERVER', description: '추천 기능 개선 ' * 20),
            ],
          ),
        ],
      );
    await tester.pumpWidget(
      MaterialApp(
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(
            context,
          ).copyWith(textScaler: const TextScaler.linear(2)),
          child: child!,
        ),
        home: ReleaseNotesScreen(repository: repository),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('서비스 업데이트'));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}

class _Repository implements ReleaseNotesRepository {
  late Future<ReleaseNotesPage> Function(String?) handler;
  final List<String?> cursors = [];

  @override
  Future<ReleaseNotesPage> fetch({String? cursor}) {
    cursors.add(cursor);
    return handler(cursor);
  }
}
