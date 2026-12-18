import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_mobile_ads/google_mobile_ads.dart';
import 'package:google_mobile_ads/src/ad_instance_manager.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/services/interstitial_ad_service.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';
import 'package:recommend_food_app/widgets/ad_banner_view.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  final consent = PersonalDataProcessingConsentService.instance;
  final calls = <MethodCall>[];
  final logs = <String>[];
  late DebugPrintCallback originalPrint;

  Future<void> event(int id, String name, {Object? error}) async {
    final done = Completer<void>();
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .handlePlatformMessage(
          instanceManager.channel.name,
          instanceManager.channel.codec.encodeMethodCall(
            MethodCall('onAdEvent', {
              'adId': id,
              'eventName': name,
              'loadAdError': ?error,
              'error': ?error,
            }),
          ),
          (_) => done.complete(),
        );
    await done.future;
  }

  List<MethodCall> methods(String method) =>
      calls.where((call) => call.method == method).toList();
  int adId(MethodCall call) => (call.arguments as Map)['adId'] as int;

  setUp(() async {
    await consent.reset();
    calls.clear();
    logs.clear();
    originalPrint = debugPrint;
    debugPrint = (message, {wrapWidth}) {
      if (message != null) logs.add(message);
    };
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(instanceManager.channel, (call) async {
          calls.add(call);
          return null;
        });
  });

  tearDown(() async {
    await consent.reset();
    debugPrint = originalPrint;
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(instanceManager.channel, null);
  });

  test('표시 준비 전 호출과 표시 실패를 구분', () async {
    final service = InterstitialAdService();
    await service.showIfReady();
    await Future<void>.delayed(Duration.zero);
    final id = adId(methods('loadInterstitialAd').last);
    await event(id, 'onAdLoaded');
    final showing = service.showIfReady();
    await Future<void>.delayed(Duration.zero);
    await event(
      id,
      'onFailedToShowFullScreenContent',
      error: AdError(0, 'test', 'show failed'),
    );
    await showing;
    expect(logs.any((l) => l.endsWith(' show_failed')), true);
    service.dispose();
  });

  testWidgets('배너의 늦은 응답 폐기·노출·화면 해제·실패를 구분', (tester) async {
    await tester.pumpWidget(const MaterialApp(home: AdBannerView()));
    final oldId = adId(methods('loadBannerAd').last);
    expect(
      (methods('loadBannerAd').last.arguments['request'] as AdRequest)
          .nonPersonalizedAds,
      true,
    );
    await consent.applyDecision(ConsentType.personalizedAds, true);
    await tester.pump();
    final newId = adId(methods('loadBannerAd').last);
    expect(
      (methods('loadBannerAd').last.arguments['request'] as AdRequest)
          .nonPersonalizedAds,
      false,
    );
    await tester.runAsync(() => event(oldId, 'onAdLoaded'));
    expect(methods('disposeAd').map(adId), contains(oldId));
    await tester.runAsync(() => event(newId, 'onAdLoaded'));
    await tester.runAsync(() => event(newId, 'onAdImpression'));
    expect(
      logs.any((l) => l.contains('banner') && l.endsWith(' impression')),
      true,
    );
    await consent.applyDecision(ConsentType.personalizedAds, false);
    await tester.pump();
    expect(methods('disposeAd').map(adId), contains(newId));
    expect(
      (methods('loadBannerAd').last.arguments['request'] as AdRequest)
          .nonPersonalizedAds,
      true,
    );
    expect(logs.any((l) => l.contains('reason=consent_changed')), true);
    final failedId = adId(methods('loadBannerAd').last);
    await tester.runAsync(
      () => event(
        failedId,
        'onAdFailedToLoad',
        error: LoadAdError(3, 'test', 'no fill', null),
      ),
    );
    expect(logs.any((l) => l.contains('reason=load_failed')), true);
    await consent.applyDecision(ConsentType.personalizedAds, true);
    await tester.pump();
    final pendingId = adId(methods('loadBannerAd').last);
    await tester.pumpWidget(const SizedBox());
    await tester.runAsync(() => event(pendingId, 'onAdLoaded'));
    expect(logs.any((l) => l.contains('reason=widget_disposed')), true);
    debugPrint = debugPrintSynchronously;
  });

  testWidgets('표시 콜백이 오지 않으면 시간 초과 폐기를 기록', (tester) async {
    final service = InterstitialAdService();
    service.load();
    await tester.pump();
    final id = adId(methods('loadInterstitialAd').last);
    await tester.runAsync(() => event(id, 'onAdLoaded'));
    final showing = service.showIfReady();
    await tester.pump(const Duration(seconds: 31));
    await showing;
    expect(logs.any((l) => l.contains('reason=show_timeout')), true);
    service.dispose();
    debugPrint = debugPrintSynchronously;
  });

  test('철회 후 새 광고를 유지하고 늦은 응답 폐기와 실제 표시를 같은 번호로 추적', () async {
    await consent.applyDecision(ConsentType.personalizedAds, true);
    final service = InterstitialAdService();
    service.load();
    await Future<void>.delayed(Duration.zero);
    final oldId = adId(methods('loadInterstitialAd').single);
    await consent.applyDecision(ConsentType.personalizedAds, false);
    await Future<void>.delayed(Duration.zero);
    final newLoad = methods('loadInterstitialAd').last;
    final newId = adId(newLoad);
    expect(
      (newLoad.arguments['request'] as AdRequest).nonPersonalizedAds,
      true,
    );
    await event(newId, 'onAdLoaded');
    await event(oldId, 'onAdLoaded');
    expect(methods('disposeAd').map(adId), contains(oldId));
    final showing = service.showIfReady();
    await Future<void>.delayed(Duration.zero);
    expect(adId(methods('showAdWithoutView').single), newId);
    await event(newId, 'onAdShowedFullScreenContent');
    await event(newId, 'onAdImpression');
    await event(newId, 'onAdDismissedFullScreenContent');
    await showing;
    service.dispose();

    final stale = logs.singleWhere((l) => l.contains('reason=stale_response'));
    final shown = logs.singleWhere((l) => l.endsWith(' shown'));
    final identity = RegExp(r'interstitial #\d+ revision=\d+ npa=\d');
    expect(stale, contains('npa=0'));
    expect(shown, contains('npa=1'));
    expect(
      identity.firstMatch(stale)!.group(0),
      isNot(identity.firstMatch(shown)!.group(0)),
    );
    expect(logs.any((l) => l.endsWith(' impression')), true);
    expect(logs.any((l) => l.contains('show_requested')), true);
  });

  test('준비된 광고는 동의 변경으로 폐기되고 새 광고의 로드 실패가 별도로 기록', () async {
    final service = InterstitialAdService();
    service.load();
    await Future<void>.delayed(Duration.zero);
    final oldId = adId(methods('loadInterstitialAd').single);
    await event(oldId, 'onAdLoaded');
    await consent.applyDecision(ConsentType.personalizedAds, true);
    await Future<void>.delayed(Duration.zero);
    expect(methods('disposeAd').map(adId), contains(oldId));
    expect(logs.any((l) => l.contains('reason=consent_changed')), true);
    final newId = adId(methods('loadInterstitialAd').last);
    await event(
      newId,
      'onAdFailedToLoad',
      error: LoadAdError(3, 'test', 'no fill', null),
    );
    expect(logs.any((l) => l.endsWith(' load_failed')), true);
    service.dispose();
  });
}
