import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';

void main() {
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
    expect(crashDiagnosticsStates, [false, true]);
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
    expect(crashDiagnosticsStates, [false, true, false]);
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
