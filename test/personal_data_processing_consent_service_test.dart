import 'dart:async';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';

void main() {
  test('다른 계정·이전 조회·저장 이전 조회 응답은 처리하지 않음', () async {
    final service = PersonalDataProcessingConsentService();
    final oldSession = service.beginRequest();
    await service.reset();
    await service.applyConsents([
      _consent(ConsentType.personalizedAds, agreed: true),
    ], request: oldSession);
    final oldQuery = service.beginRequest();
    final latest = service.beginRequest();
    await service.applyConsents([], request: latest);
    await service.applyConsents([
      _consent(ConsentType.personalizedAds, agreed: true),
    ], request: oldQuery);
    final beforeDecision = service.beginRequest();
    await service.applyDecision(ConsentType.personalizedAds, false);
    await service.applyConsents([
      _consent(ConsentType.personalizedAds, agreed: true),
    ], request: beforeDecision);
    expect(service.createAdRequest().nonPersonalizedAds, isTrue);
  });
  test('같은 유형은 최신 저장만 반영하고 다른 유형 저장은 독립적으로 반영', () async {
    final service = PersonalDataProcessingConsentService();
    final old = service.beginRequest(type: ConsentType.personalizedAds);
    final ads = service.beginRequest(type: ConsentType.personalizedAds);
    final crash = service.beginRequest(type: ConsentType.crashDiagnostics);
    await service.applyDecision(
      ConsentType.personalizedAds,
      false,
      request: ads,
    );
    await service.applyDecision(
      ConsentType.crashDiagnostics,
      true,
      request: crash,
    );
    await service.applyDecision(
      ConsentType.personalizedAds,
      true,
      request: old,
    );
    expect(service.personalizedAdsAllowed, isFalse);
    expect(service.crashDiagnosticsAllowed, isTrue);
    expect(service.isCurrentRequest(crash), isTrue);
  });
  test('다른 유형·용도의 요청 토큰은 무시', () async {
    final service = PersonalDataProcessingConsentService();
    final update = service.beginRequest(type: ConsentType.personalizedAds);
    await service.applyConsents([
      _consent(ConsentType.personalizedAds, agreed: true),
    ], request: update);
    await service.applyDecision(
      ConsentType.crashDiagnostics,
      true,
      request: update,
    );
    final query = service.beginRequest();
    await service.applyDecision(
      ConsentType.personalizedAds,
      true,
      request: query,
    );
    expect(service.personalizedAdsAllowed, isFalse);
    expect(service.crashDiagnosticsAllowed, isFalse);
  });
  test('SDK 대기 중 요청이 무효화되면 진단 허용을 복원하지 않음', () async {
    final service = PersonalDataProcessingConsentService();
    final gate = Completer<void>();
    await service.setCrashDiagnosticsHandler((enabled) async {
      if (enabled) await gate.future;
    });
    final request = service.beginRequest();
    final pending = service.applyConsents([
      _consent(ConsentType.crashDiagnostics, agreed: true),
    ], request: request);
    service.beginRequest(type: ConsentType.crashDiagnostics);
    gate.complete();
    await pending;
    expect(service.crashDiagnosticsAllowed, isFalse);
  });
  test('활성화 대기 중 철회는 SDK에 전달되고 오래된 활성화 완료가 상태를 되돌리지 않음', () async {
    final service = PersonalDataProcessingConsentService();
    final grant = Completer<void>();
    final states = <bool>[];
    await service.setCrashDiagnosticsHandler((enabled) async {
      states.add(enabled);
      if (enabled) await grant.future;
    });
    final pending = service.applyDecision(ConsentType.crashDiagnostics, true);
    await service.applyDecision(ConsentType.crashDiagnostics, false);
    grant.complete();
    await pending;
    expect(states, [true, false]);
    expect(service.crashDiagnosticsAllowed, isFalse);
  });
  test('다른 동의 유형은 광고·진단 처리를 활성화하지 않음', () async {
    final service = PersonalDataProcessingConsentService();
    await service.applyConsents([
      for (final type in [
        ConsentType.googleProfile,
        ConsentType.serviceTerms,
        ConsentType.privacyProcessing,
        ConsentType.historyUsage,
      ])
        _consent(type, agreed: true),
    ]);
    expect(service.personalizedAdsAllowed, isFalse);
    expect(service.crashDiagnosticsAllowed, isFalse);
  });
  test('연결 시 서버 복원 전 임시 미동의를 전달하지 않고 빈 동의 복원은 전달', () async {
    final service = PersonalDataProcessingConsentService();
    final states = <bool>[];
    await service.setCrashDiagnosticsHandler(
      (enabled) async => states.add(enabled),
    );
    expect(states, isEmpty);
    await service.applyConsents([]);
    expect(states, [false]);
    await service.reset();
    expect(states, [false, false]);
  });

  test('철회 비동기 작업 중에도 새 오류 기록은 즉시 차단', () async {
    final service = PersonalDataProcessingConsentService();
    final deletion = Completer<void>();
    await service.setCrashDiagnosticsHandler((enabled) async {
      if (!enabled) await deletion.future;
    });
    await service.applyDecision(ConsentType.crashDiagnostics, true);
    final revoke = service.applyDecision(ConsentType.crashDiagnostics, false);
    expect(service.crashDiagnosticsAllowed, isFalse);
    deletion.complete();
    await revoke;
  });
  test('선택 동의가 없으면 비맞춤형 광고 요청을 생성한다', () {
    final service = PersonalDataProcessingConsentService();

    final request = service.createAdRequest();

    expect(request.nonPersonalizedAds, isTrue);
    expect(service.crashDiagnosticsAllowed, isFalse);
  });

  test('서버의 현재 선택 동의를 개인화 처리 상태에 반영한다', () async {
    final service = PersonalDataProcessingConsentService();
    final crashDiagnosticsStates = <bool>[];
    await service.setCrashDiagnosticsHandler((enabled) async {
      crashDiagnosticsStates.add(enabled);
    });

    await service.applyConsents([
      _consent(ConsentType.personalizedAds, agreed: true),
      _consent(ConsentType.crashDiagnostics, agreed: true),
    ]);

    expect(service.createAdRequest().nonPersonalizedAds, isFalse);
    expect(service.crashDiagnosticsAllowed, isTrue);
    expect(crashDiagnosticsStates, [true]);
  });

  test('철회와 초기화가 개인화 처리를 즉시 비활성화한다', () async {
    final service = PersonalDataProcessingConsentService();
    var advertisingChanges = 0;
    final crashDiagnosticsStates = <bool>[];
    service.addListener(() => advertisingChanges += 1);
    await service.setCrashDiagnosticsHandler((enabled) async {
      crashDiagnosticsStates.add(enabled);
    });
    await service.applyDecision(ConsentType.personalizedAds, true);
    await service.applyDecision(ConsentType.crashDiagnostics, true);

    await service.reset();

    expect(service.personalizedAdsAllowed, isFalse);
    expect(service.crashDiagnosticsAllowed, isFalse);
    expect(service.createAdRequest().nonPersonalizedAds, isTrue);
    expect(advertisingChanges, 2);
    expect(crashDiagnosticsStates, [true, false]);
  });

  test('Crashlytics 적용이 실패하면 로컬 동의 상태를 유지한다', () async {
    final service = PersonalDataProcessingConsentService();
    await service.setCrashDiagnosticsHandler((enabled) async {
      if (enabled) {
        throw StateError('Crashlytics 적용 실패');
      }
    });

    await expectLater(
      service.applyDecision(ConsentType.crashDiagnostics, true),
      throwsStateError,
    );

    expect(service.crashDiagnosticsAllowed, isFalse);
  });
}

OptionalConsent _consent(ConsentType type, {required bool agreed}) {
  return OptionalConsent(
    documentId: '${type.id}-document',
    type: type,
    version: 'v1',
    title: type.id,
    contentUrl: Uri.parse('https://meochuri.xyz/privacy/${type.id}'),
    effectiveAt: DateTime.utc(2026, 8, 10),
    agreed: agreed,
  );
}
