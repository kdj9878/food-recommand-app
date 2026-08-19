import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/privacy_consent_settings_screen.dart';
import 'package:recommend_food_app/screens/settings_screen.dart';

import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('설정에서 개인정보 및 동의 관리 화면으로 이동', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: _OptionalConsentRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('검색 이력 활용'), findsNothing);
    expect(
      find.byKey(const ValueKey('historyUsageConsentSwitch')),
      findsNothing,
    );
    await tester.tap(find.text('개인정보 및 동의 관리'));
    await tester.pumpAndSettle();

    expect(find.byType(PrivacyConsentSettingsScreen), findsOneWidget);
    expect(find.text('선택 동의'), findsOneWidget);
  });

  testWidgets('현재 선택 동의를 조회하고 미동의 항목에 동의', (tester) async {
    final repository = _OptionalConsentRepository();
    ConsentType? changedType;
    bool? changedAgreement;

    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: repository,
          onConsentChanged: (type, agreed) async {
            changedType = type;
            changedAgreement = agreed;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('맞춤형 광고 활용 동의'), findsOneWidget);
    expect(find.text('최종 개정일 2026. 8. 1.'), findsOneWidget);

    await tester.tap(
      find.byKey(const ValueKey('optionalConsentSwitch-ads-v1')),
    );
    await tester.pumpAndSettle();

    expect(repository.lastDocumentId, 'ads-v1');
    expect(repository.lastAgreement, isTrue);
    expect(changedType, ConsentType.personalizedAds);
    expect(changedAgreement, isTrue);
    expect(find.text('최종 개정일 2026. 8. 1.'), findsOneWidget);
    expect(find.textContaining('동의함'), findsNothing);
    expect(find.textContaining('동의하지 않음'), findsNothing);
  });

  testWidgets('이력 활용 동의 철회 전에 데이터 삭제 영향을 확인', (tester) async {
    final repository = _OptionalConsentRepository(
      initialConsents: [_historyConsent(agreed: true)],
    );

    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(consentRepository: repository),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(
      find.byKey(const ValueKey('optionalConsentSwitch-history-v1')),
    );
    await tester.pumpAndSettle();

    expect(find.text('검색·행동 이력 활용 동의를 철회할까요?'), findsOneWidget);
    expect(
      find.text('철회하면 검색 이력과 선호도 데이터가 삭제되고 공통 추천으로 전환됩니다.'),
      findsOneWidget,
    );
    expect(repository.lastAgreement, isNull);

    await tester.tap(find.text('동의 철회'));
    await tester.pumpAndSettle();

    expect(repository.lastAgreement, isFalse);
    expect(find.text('최종 개정일 2026. 7. 15.'), findsOneWidget);
  });

  testWidgets('문서 아이콘을 누를 때만 현재 전문 URL을 열기', (tester) async {
    Uri? openedUri;
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: _OptionalConsentRepository(),
          openDocument: (uri) async {
            openedUri = uri;
            return true;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('맞춤형 광고 활용 동의'));
    await tester.pump();
    expect(openedUri, isNull);

    await tester.tap(find.byTooltip('맞춤형 광고 활용 동의 전문 보기'));
    await tester.pump();

    expect(openedUri, Uri.parse('https://example.com/privacy/ads-v1'));
  });

  testWidgets('문서 URL 실행 채널이 실패하면 오류를 안내', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: _OptionalConsentRepository(),
          openDocument: (_) => throw PlatformException(code: 'unavailable'),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('맞춤형 광고 활용 동의 전문 보기'));
    await tester.pump();

    expect(find.text('문서 전문을 열 수 없습니다.'), findsOneWidget);
  });

  testWidgets('선택 동의 조회 실패 시 일반화된 오류와 재시도를 표시', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: _OptionalConsentRepository(
            loadError: const AuthException('internal database error'),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.text('개인정보 동의 설정을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'),
      findsOneWidget,
    );
    expect(find.textContaining('database'), findsNothing);
    expect(find.text('다시 시도'), findsOneWidget);
  });

  testWidgets('선택 동의 조회를 재시도하면 서버 상태를 다시 표시', (tester) async {
    final repository = _OptionalConsentRepository(loadFailuresRemaining: 1);
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(consentRepository: repository),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('다시 시도'), findsOneWidget);
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();

    expect(repository.loadCalls, 2);
    expect(find.text('맞춤형 광고 활용 동의'), findsOneWidget);
    expect(find.text('다시 시도'), findsNothing);
  });

  testWidgets('선택 동의 저장이 실패하면 스위치와 후속 상태를 변경하지 않음', (tester) async {
    final repository = _OptionalConsentRepository(
      updateError: const AuthException('save failed'),
    );
    var callbackCalls = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: repository,
          onConsentChanged: (_, _) async {
            callbackCalls += 1;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    final switchFinder = find.byKey(
      const ValueKey('optionalConsentSwitch-ads-v1'),
    );
    await tester.tap(switchFinder);
    await tester.pumpAndSettle();

    expect(repository.agreements, [true]);
    expect(callbackCalls, 0);
    expect(tester.widget<Switch>(switchFinder).value, isFalse);
    expect(
      find.text('개인정보 동의 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.'),
      findsOneWidget,
    );
  });

  testWidgets('동의 후속 처리가 실패하면 서버 결정을 이전 상태로 되돌림', (tester) async {
    final repository = _OptionalConsentRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(
          consentRepository: repository,
          onConsentChanged: (_, _) async {
            throw const AuthException('Google 권한 실패');
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(
      find.byKey(const ValueKey('optionalConsentSwitch-ads-v1')),
    );
    await tester.pumpAndSettle();

    expect(repository.agreements, [true, false]);
    expect(
      find.text('개인정보 동의 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.'),
      findsOneWidget,
    );
  });
}

class _OptionalConsentRepository extends MockAuthRepository {
  _OptionalConsentRepository({
    List<OptionalConsent>? initialConsents,
    this.loadError,
    this.loadFailuresRemaining = 0,
    this.updateError,
  }) : _consents = initialConsents ?? [_adsConsent(agreed: false)];

  List<OptionalConsent> _consents;
  final AuthException? loadError;
  int loadFailuresRemaining;
  final AuthException? updateError;
  int loadCalls = 0;
  String? lastDocumentId;
  bool? lastAgreement;
  final List<bool> agreements = [];

  @override
  Future<List<OptionalConsent>> getOptionalConsents() async {
    loadCalls += 1;
    if (loadFailuresRemaining > 0) {
      loadFailuresRemaining -= 1;
      throw const AuthException('temporary load failure');
    }
    final error = loadError;
    if (error != null) {
      throw error;
    }
    return _consents;
  }

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
  }) async {
    lastDocumentId = documentId;
    lastAgreement = agreed;
    agreements.add(agreed);
    final error = updateError;
    if (error != null) {
      throw error;
    }
    final current = _consents.singleWhere(
      (consent) => consent.documentId == documentId,
    );
    final updated = OptionalConsent(
      documentId: current.documentId,
      type: current.type,
      version: current.version,
      title: current.title,
      contentUrl: current.contentUrl,
      effectiveAt: current.effectiveAt,
      agreed: agreed,
      decidedAt: DateTime.utc(2026, 8, 10),
    );
    _consents = [updated];
    return updated;
  }
}

OptionalConsent _adsConsent({required bool agreed}) => OptionalConsent(
  documentId: 'ads-v1',
  type: ConsentType.personalizedAds,
  version: 'ads-v1',
  title: '맞춤형 광고 활용 동의',
  contentUrl: Uri.parse('https://example.com/privacy/ads-v1'),
  effectiveAt: DateTime.utc(2026, 8, 1),
  agreed: agreed,
);

OptionalConsent _historyConsent({required bool agreed}) => OptionalConsent(
  documentId: 'history-v1',
  type: ConsentType.historyUsage,
  version: 'privacy-v1',
  title: '검색·행동 이력 활용 동의',
  contentUrl: Uri.parse('https://example.com/privacy/history-v1'),
  effectiveAt: DateTime.utc(2026, 7, 15),
  agreed: agreed,
);
