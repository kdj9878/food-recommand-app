import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/required_reconsent_screen.dart';

void main() {
  testWidgets('모든 중요 문서에 동의해야 계속할 수 있다', (tester) async {
    final repository = _ScreenAuthRepository();
    var completed = false;
    await tester.pumpWidget(
      MaterialApp(
        home: RequiredReconsentScreen(
          authRepository: repository,
          initialDocuments: repository.documents,
          onCompleted: () async => completed = true,
          onLogout: () async {},
        ),
      ),
    );

    final continueButton = find.byKey(const Key('agree-required-consents'));
    expect(tester.widget<FilledButton>(continueButton).onPressed, isNull);

    await tester.tap(find.byKey(const Key('required-reconsent-all')));
    await tester.pump();
    await tester.tap(continueButton);
    await tester.pumpAndSettle();

    expect(repository.agreedIds, ['important-terms']);
    expect(completed, isTrue);
  });

  testWidgets('재동의를 거부하면 로그아웃 동작을 실행한다', (tester) async {
    final repository = _ScreenAuthRepository();
    var loggedOut = false;
    await tester.pumpWidget(
      MaterialApp(
        home: RequiredReconsentScreen(
          authRepository: repository,
          initialDocuments: repository.documents,
          onCompleted: () async {},
          onLogout: () async => loggedOut = true,
        ),
      ),
    );

    await tester.tap(find.byKey(const Key('logout-without-reconsent')));
    await tester.pumpAndSettle();

    expect(loggedOut, isTrue);
  });

  testWidgets('저장 응답이 유실되어도 서버에 미동의 문서가 없으면 완료한다', (tester) async {
    final repository = _ScreenAuthRepository(failAfterSave: true);
    var completed = false;
    await tester.pumpWidget(
      MaterialApp(
        home: RequiredReconsentScreen(
          authRepository: repository,
          initialDocuments: repository.documents,
          onCompleted: () async => completed = true,
          onLogout: () async {},
        ),
      ),
    );

    await tester.tap(find.byKey(const Key('required-reconsent-all')));
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(completed, isTrue);
  });
}

class _ScreenAuthRepository extends MockAuthRepository {
  _ScreenAuthRepository({this.failAfterSave = false});

  final bool failAfterSave;
  List<String>? agreedIds;
  bool _pending = true;

  final List<ConsentDocument> documents = [
    ConsentDocument(
      id: 'important-terms',
      type: ConsentType.serviceTerms,
      version: '2026-09-01',
      title: '서비스 이용약관',
      required: true,
      effectiveAt: DateTime.utc(2026, 9),
      contentUrl: Uri.parse('https://meochuri.xyz/legal/terms/2026-09-01'),
    ),
  ];

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async =>
      _pending ? documents : const [];

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {
    agreedIds = documentIds.toList(growable: false);
    _pending = false;
    if (failAfterSave) {
      throw const AuthException('응답을 확인하지 못했습니다.');
    }
  }
}
