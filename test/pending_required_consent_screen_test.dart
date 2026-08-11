import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/pending_required_consent_screen.dart';

void main() {
  testWidgets('모든 현재 필수 문서 동의 후 결정을 저장한다', (tester) async {
    final repository = _RequiredConsentAuthRepository();
    var completed = false;
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: repository,
          initialDocuments: _documents,
          onCompleted: () async => completed = true,
          onLogout: () async {},
        ),
      ),
    );

    expect(find.text('개정된 필수 문서를 확인해 주세요'), findsOneWidget);
    expect(
      tester
          .widget<FilledButton>(
            find.byKey(const Key('agree-required-consents')),
          )
          .onPressed,
      isNull,
    );

    await tester.tap(find.byType(Checkbox).first);
    await tester.pump();
    await tester.tap(find.byType(Checkbox).last);
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(repository.agreedDocumentIds, {'terms-v2', 'privacy-v2'});
    expect(completed, isTrue);
  });

  testWidgets('문서 행은 선택하고 문서 아이콘만 전문을 연다', (tester) async {
    var openedCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: _RequiredConsentAuthRepository(),
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async {},
          openDocument: (_) async {
            openedCount += 1;
            return true;
          },
        ),
      ),
    );

    await tester.tap(find.text('[필수] 서비스 이용약관'));
    await tester.pump();
    expect(openedCount, 0);

    await tester.tap(find.byIcon(Icons.description_outlined));
    await tester.pump();
    expect(openedCount, 1);
  });

  testWidgets('선택한 필수 문서를 다시 누르면 선택을 해제한다', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: _RequiredConsentAuthRepository(),
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async {},
        ),
      ),
    );

    await tester.tap(find.byType(Checkbox));
    await tester.pump();
    await tester.tap(find.byType(Checkbox));
    await tester.pump();

    expect(tester.widget<Checkbox>(find.byType(Checkbox)).value, isFalse);
    expect(
      tester
          .widget<FilledButton>(
            find.byKey(const Key('agree-required-consents')),
          )
          .onPressed,
      isNull,
    );
  });

  testWidgets('필수 동의 저장 실패 후 최신 문서 목록을 다시 표시한다', (tester) async {
    final repository = _RequiredConsentAuthRepository(
      agreementError: const AuthException('문서 버전이 변경되었습니다.'),
      pendingDocuments: [_documents.last],
    );
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: repository,
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async {},
        ),
      ),
    );

    await tester.tap(find.byType(Checkbox));
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(find.text('문서 버전이 변경되었습니다.'), findsOneWidget);
    expect(find.text('[필수] 개인정보 처리 안내'), findsOneWidget);
    expect(find.text('[필수] 서비스 이용약관'), findsNothing);
    expect(repository.pendingRequestCount, 1);
  });

  testWidgets('저장 실패 후 동의 대상이 없으면 완료 처리한다', (tester) async {
    var completed = false;
    final repository = _RequiredConsentAuthRepository(
      agreementError: const AuthException('이미 처리된 문서입니다.'),
      pendingDocuments: const [],
    );
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: repository,
          initialDocuments: [_documents.first],
          onCompleted: () async => completed = true,
          onLogout: () async {},
        ),
      ),
    );

    await tester.tap(find.byType(Checkbox));
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(completed, isTrue);
  });

  testWidgets('저장과 최신 목록 조회가 모두 실패하면 최초 오류를 유지한다', (tester) async {
    final repository = _RequiredConsentAuthRepository(
      agreementError: const AuthException('동의를 저장하지 못했습니다.'),
      pendingError: const AuthException('최신 문서를 불러오지 못했습니다.'),
    );
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: repository,
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async {},
        ),
      ),
    );

    await tester.tap(find.byType(Checkbox));
    await tester.pump();
    await tester.tap(find.byKey(const Key('agree-required-consents')));
    await tester.pumpAndSettle();

    expect(find.text('동의를 저장하지 못했습니다.'), findsOneWidget);
    expect(find.text('[필수] 서비스 이용약관'), findsOneWidget);
  });

  testWidgets('문서 전문을 열지 못하면 안내 메시지를 표시한다', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: _RequiredConsentAuthRepository(),
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async {},
          openDocument: (_) async => false,
        ),
      ),
    );

    await tester.tap(find.byIcon(Icons.description_outlined));
    await tester.pump();

    expect(find.text('문서 전문을 열 수 없습니다.'), findsOneWidget);
  });

  testWidgets('로그아웃을 누르면 제한 화면의 로그아웃 콜백을 실행한다', (tester) async {
    var loggedOut = false;
    await tester.pumpWidget(
      MaterialApp(
        home: PendingRequiredConsentScreen(
          authRepository: _RequiredConsentAuthRepository(),
          initialDocuments: [_documents.first],
          onCompleted: () async {},
          onLogout: () async => loggedOut = true,
        ),
      ),
    );

    await tester.tap(find.text('로그아웃'));
    await tester.pump();

    expect(loggedOut, isTrue);
  });
}

final _documents = [
  ConsentDocument(
    id: 'terms-v2',
    type: ConsentType.serviceTerms,
    version: 'terms-v2',
    title: '서비스 이용약관',
    required: true,
    effectiveAt: DateTime.utc(2026, 8, 10),
    contentUrl: Uri.parse('https://meochuri.xyz/terms/terms-v2'),
  ),
  ConsentDocument(
    id: 'privacy-v2',
    type: ConsentType.privacyProcessing,
    version: 'privacy-v2',
    title: '개인정보 처리 안내',
    required: true,
    effectiveAt: DateTime.utc(2026, 8, 10),
    contentUrl: Uri.parse('https://meochuri.xyz/privacy/privacy-v2'),
  ),
];

class _RequiredConsentAuthRepository extends MockAuthRepository {
  _RequiredConsentAuthRepository({
    this.agreementError,
    this.pendingError,
    List<ConsentDocument>? pendingDocuments,
  }) : pendingDocuments = pendingDocuments ?? _documents;

  final AuthException? agreementError;
  final AuthException? pendingError;
  final List<ConsentDocument> pendingDocuments;
  Set<String>? agreedDocumentIds;
  int pendingRequestCount = 0;

  @override
  Future<List<ConsentDocument>> getPendingRequiredConsents() async {
    pendingRequestCount += 1;
    final error = pendingError;
    if (error != null) {
      throw error;
    }
    return pendingDocuments;
  }

  @override
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds) async {
    final error = agreementError;
    if (error != null) {
      throw error;
    }
    agreedDocumentIds = documentIds.toSet();
  }
}
