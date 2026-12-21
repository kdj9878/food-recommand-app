import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/services/auth_flow.dart';
import 'package:recommend_food_app/services/crash_diagnostics_consent_controller.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';
import 'helpers/test_food_repository.dart';

OptionalConsent consent(ConsentType type, bool agreed) => OptionalConsent(
  documentId: type.id,
  type: type,
  version: 'test',
  title: type.id,
  contentUrl: Uri.parse('https://example.com/consent'),
  effectiveAt: DateTime.utc(2026),
  agreed: agreed,
);
List<OptionalConsent> state(bool agreed) => [
  for (final t in [ConsentType.personalizedAds, ConsentType.crashDiagnostics])
    consent(t, agreed),
];

void main() {
  test('늦은 진단 활성화 완료는 로그아웃 뒤 광고 ON을 복원하지 않아야 함', () async {
    final service = PersonalDataProcessingConsentService();
    final gate = Completer<void>();
    await service.setCrashDiagnosticsHandler((enabled) async {
      if (enabled) await gate.future;
    });
    final pending = service.applyConsents(state(true));
    await service.reset();
    expect(
      [service.personalizedAdsAllowed, service.crashDiagnosticsAllowed],
      [false, false],
    );
    gate.complete();
    await pending;
    expect(
      [service.personalizedAdsAllowed, service.crashDiagnosticsAllowed],
      [false, false],
    );
  });
  test('진단 폐기 대기 중에도 로그아웃은 광고를 즉시 OFF로 전환해야 함', () async {
    final service = PersonalDataProcessingConsentService();
    await service.applyDecision(ConsentType.personalizedAds, true);
    final gate = Completer<void>();
    await service.setCrashDiagnosticsHandler((enabled) async {
      if (!enabled) await gate.future;
    });
    final reset = service.reset();
    final adsWhileWaiting = service.personalizedAdsAllowed;
    gate.complete();
    await reset;
    expect(adsWhileWaiting, isFalse);
  });
  testWidgets('실제 AuthFlow의 늦은 조회 결과는 계정 전환 후 OFF를 덮지 않아야 함', (tester) async {
    final service = PersonalDataProcessingConsentService.instance;
    await service.setCrashDiagnosticsHandler((_) async {});
    await service.reset();
    addTearDown(service.reset);
    final repository = _DelayedRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => TextButton(
            onPressed: () => AuthFlow(
              authRepository: repository,
              foodRepository: const TestFoodRepository(),
            ).signInWithProvider(context, AuthProvider.google),
            child: const Text('start'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('start'));
    await tester.pump();
    expect(repository.started, isTrue);
    await repository.signOut();
    await service.reset();
    await service.applyConsents(state(false));
    repository.response.complete(state(true));
    await tester.pumpAndSettle();
    expect(
      [service.personalizedAdsAllowed, service.crashDiagnosticsAllowed],
      [false, false],
    );
  });
  test('Crashlytics 조회 지연 중 철회는 send 대신 delete를 선택', () async {
    final client = _Client();
    final store = _Store();
    final controller = CrashDiagnosticsConsentController(client, store);
    final grant = controller.apply(true);
    await client.started.future;
    final revoke = controller.apply(false);
    client.response.complete(true);
    await Future.wait([grant, revoke]);
    expect(client.calls, ['disable', 'check', 'delete']);
    expect(store.eligible, isFalse);
  });
}

class _DelayedRepository extends MockAuthRepository {
  _DelayedRepository() : super(isRegistered: true);
  final response = Completer<List<OptionalConsent>>();
  bool started = false;
  @override
  Future<List<OptionalConsent>> getOptionalConsents() {
    started = true;
    return response.future;
  }
}

class _Store implements CrashDiagnosticsSessionStore {
  bool eligible = true;
  @override
  Future<bool> readEligibleSession() async => eligible;
  @override
  Future<void> writeEligibleSession(bool value) async {
    eligible = value;
  }
}

class _Client implements CrashDiagnosticsClient {
  final started = Completer<void>();
  final response = Completer<bool>();
  final calls = <String>[];
  @override
  Future<void> disableAutomaticCollection() async {
    calls.add('disable');
  }

  @override
  Future<bool> checkForUnsentReports() {
    calls.add('check');
    started.complete();
    return response.future;
  }

  @override
  Future<void> sendUnsentReports() async {
    calls.add('send');
  }

  @override
  Future<void> deleteUnsentReports() async {
    calls.add('delete');
  }
}
