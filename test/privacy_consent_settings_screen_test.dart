import 'dart:async';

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
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';

import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('조회 중 결정이 바뀌면 오래된 결과 대신 현재 상태를 다시 조회', (tester) async {
    final processing = PersonalDataProcessingConsentService.instance;
    await processing.reset();
    addTearDown(processing.reset);
    final gate = Completer<List<OptionalConsent>>();
    final repository = _DelayedLoadRepository(gate);
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentSettingsScreen(consentRepository: repository),
      ),
    );
    processing.beginRequest(type: ConsentType.personalizedAds);
    gate.complete([_adsConsent(agreed: true)]);
    await tester.pumpAndSettle();
    expect(repository.reads, 2);
    expect(tester.widget<Switch>(find.byType(Switch)).value, isFalse);
    expect(tester.takeException(), isNull);
  });
  for (final (type, fails) in [
    (ConsentType.personalizedAds, false),
    (ConsentType.personalizedAds, true),
    (ConsentType.crashDiagnostics, false),
    (ConsentType.crashDiagnostics, true),
  ]) {
    testWidgets('$type 이전 계정 응답(오류=$fails)은 화면 종료 뒤 SDK에 적용하지 않음', (
      tester,
    ) async {
      final service = PersonalDataProcessingConsentService.instance;
      await service.setCrashDiagnosticsHandler((_) async {});
      await service.reset();
      addTearDown(service.reset);
      final gate = Completer<void>();
      final repository = _OptionalConsentRepository(
        initialConsents: [_consent(type, agreed: false)],
        updateGate: gate,
        updateError: fails ? const AuthException('old request failed') : null,
      );
      await tester.pumpWidget(
        MaterialApp(
          home: SettingsScreen(
            foodRepository: const TestFoodRepository(),
            authRepository: repository,
            userProfile: const UserProfile.signedIn(),
          ),
        ),
      );
      await tester.tap(find.text('개인정보 및 동의 관리'));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(Switch));
      await tester.pumpAndSettle();
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      await service.reset();
      await service.applyConsents([]);
      gate.complete();
      await tester.pumpAndSettle();
      expect(service.personalizedAdsAllowed, isFalse);
      expect(service.crashDiagnosticsAllowed, isFalse);
      expect(repository.agreements, [true]);
      expect(tester.takeException(), isNull);
    });
  }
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

  for (final type in [
    ConsentType.personalizedAds,
    ConsentType.crashDiagnostics,
  ]) {
    testWidgets('$type 철회 응답 전에 화면을 닫아도 로컬 처리 비활성화', (tester) async {
      final service = PersonalDataProcessingConsentService.instance;
      await service.applyDecision(type, true);
      addTearDown(service.reset);
      final updateGate = Completer<void>();
      final repository = _OptionalConsentRepository(
        initialConsents: [_consent(type, agreed: true)],
        updateGate: updateGate,
      );
      await tester.pumpWidget(
        MaterialApp(
          home: SettingsScreen(
            foodRepository: const TestFoodRepository(),
            authRepository: repository,
            userProfile: const UserProfile.signedIn(),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('개인정보 및 동의 관리'));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(Switch));
      await tester.pumpAndSettle();
      await tester.tap(find.text('동의 철회'));
      await tester.pumpAndSettle();
      expect(repository.agreements, [false]);

      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(find.byType(PrivacyConsentSettingsScreen), findsNothing);
      updateGate.complete();
      await tester.pumpAndSettle();

      expect(service.personalizedAdsAllowed, isFalse);
      expect(service.crashDiagnosticsAllowed, isFalse);
      expect(repository.agreements, [false]);
      expect(tester.takeException(), isNull);
    });
  }

  for (final (fails, rollbackFails) in [
    (false, false),
    (true, false),
    (true, true),
  ]) {
    testWidgets(
      'Google 프로필 반영 중 화면 종료 후 실패($fails), 복원 실패($rollbackFails) 처리',
      (tester) async {
        final profileResult = Completer<UserProfile>();
        final repository = _OptionalConsentRepository(
          initialConsents: [_consent(ConsentType.googleProfile, agreed: false)],
          googleProfileResult: profileResult,
          failRollback: rollbackFails,
        );
        await tester.pumpWidget(
          MaterialApp(
            home: SettingsScreen(
              foodRepository: const TestFoodRepository(),
              authRepository: repository,
              userProfile: const UserProfile.signedIn(),
            ),
          ),
        );
        await tester.pumpAndSettle();
        await tester.tap(find.text('개인정보 및 동의 관리'));
        await tester.pumpAndSettle();
        await tester.tap(find.byType(Switch));
        await tester.pumpAndSettle();
        expect(repository.googleProfileCalls, 1);
        expect(repository.agreements, [true]);

        await tester.binding.handlePopRoute();
        await tester.pumpAndSettle();
        expect(find.byType(PrivacyConsentSettingsScreen), findsNothing);
        if (fails) {
          profileResult.completeError(const AuthException('프로필 저장 실패'));
        } else {
          profileResult.complete(const UserProfile.signedIn(birthYear: 1990));
        }
        await tester.pumpAndSettle();

        expect(repository.agreements, fails ? [true, false] : [true]);
        expect(
          (await repository.getOptionalConsents()).single.agreed,
          !fails || rollbackFails,
        );
        expect(tester.takeException(), isNull);
      },
    );
  }
}

class _DelayedLoadRepository extends _OptionalConsentRepository {
  _DelayedLoadRepository(this.first);
  final Completer<List<OptionalConsent>> first;
  int reads = 0;
  @override
  Future<List<OptionalConsent>> getOptionalConsents() {
    reads++;
    return reads == 1 ? first.future : super.getOptionalConsents();
  }
}

class _OptionalConsentRepository extends MockAuthRepository {
  _OptionalConsentRepository({
    List<OptionalConsent>? initialConsents,
    this.loadError,
    this.loadFailuresRemaining = 0,
    this.updateError,
    this.updateGate,
    this.googleProfileResult,
    this.failRollback = false,
  }) : _consents = initialConsents ?? [_adsConsent(agreed: false)];

  List<OptionalConsent> _consents;
  final AuthException? loadError;
  int loadFailuresRemaining;
  final AuthException? updateError;
  final Completer<void>? updateGate;
  final Completer<UserProfile>? googleProfileResult;
  final bool failRollback;
  int googleProfileCalls = 0;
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
    await updateGate?.future;
    if (failRollback && agreements.length > 1) {
      throw const AuthException('동의 복원 실패');
    }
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

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) {
    googleProfileCalls += 1;
    return googleProfileResult?.future ?? Future.value(currentProfile);
  }
}

OptionalConsent _consent(ConsentType type, {required bool agreed}) =>
    OptionalConsent(
      documentId: '${type.id}-v1',
      type: type,
      version: 'v1',
      title: type.id,
      contentUrl: Uri.parse('https://example.com/privacy/${type.id}'),
      effectiveAt: DateTime.utc(2026, 8, 1),
      agreed: agreed,
    );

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
