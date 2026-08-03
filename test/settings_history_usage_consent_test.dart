import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/history_usage_consent.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/history_usage_consent_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/screens/settings_screen.dart';

import 'helpers/test_food_repository.dart';

void main() {
  testWidgets('설정 화면에서 이력 활용 동의를 조회하고 철회', (tester) async {
    final authRepository = _HistoryUsageConsentAuthRepository();
    bool? changedConsent;

    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: authRepository,
          userProfile: const UserProfile.signedIn(),
          onHistoryUsageConsentChanged: (consented) async {
            changedConsent = consented;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    final switchFinder = find.byKey(
      const ValueKey('historyUsageConsentSwitch'),
    );
    expect(switchFinder, findsOneWidget);
    expect(tester.widget<Switch>(switchFinder).value, isTrue);

    await tester.tap(switchFinder);
    await tester.pumpAndSettle();
    expect(find.text('검색 이력 활용 동의를 철회할까요?'), findsOneWidget);
    expect(
      find.text('동의를 철회하면 검색 선호도 집계 데이터가 삭제되고 공통 추천으로 전환됩니다.'),
      findsOneWidget,
    );
    await tester.tap(find.text('동의 철회'));
    await tester.pumpAndSettle();

    expect(authRepository.lastRequestedConsent, isFalse);
    expect(changedConsent, isFalse);
    expect(tester.widget<Switch>(switchFinder).value, isFalse);
  });

  testWidgets('동의 변경 실패 시 백엔드 메시지 대신 사용자용 안내를 표시', (tester) async {
    final authRepository = _HistoryUsageConsentAuthRepository(
      updateError: const AuthException(
        'could not execute statement; constraint [history_usage_consent]',
      ),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: authRepository,
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('historyUsageConsentSwitch')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('동의 철회'));
    await tester.pumpAndSettle();

    expect(
      find.text('검색 이력 활용 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.'),
      findsOneWidget,
    );
    expect(find.textContaining('constraint'), findsNothing);
  });

  testWidgets('동의 철회 안내에서 취소하면 상태 변경 요청을 보내지 않음', (tester) async {
    final authRepository = _HistoryUsageConsentAuthRepository();

    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: authRepository,
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final switchFinder = find.byKey(
      const ValueKey('historyUsageConsentSwitch'),
    );
    await tester.tap(switchFinder);
    await tester.pumpAndSettle();
    await tester.tap(find.text('취소'));
    await tester.pumpAndSettle();

    expect(authRepository.lastRequestedConsent, isNull);
    expect(tester.widget<Switch>(switchFinder).value, isTrue);
  });

  testWidgets('검색 이력 활용 문구를 눌러도 철회 Alert를 표시하지 않음', (tester) async {
    final authRepository = _HistoryUsageConsentAuthRepository();

    await tester.pumpWidget(
      MaterialApp(
        home: SettingsScreen(
          foodRepository: const TestFoodRepository(),
          authRepository: authRepository,
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('검색 이력 활용'));
    await tester.pumpAndSettle();

    expect(find.byType(AlertDialog), findsNothing);
    expect(authRepository.lastRequestedConsent, isNull);
    expect(
      tester
          .widget<Switch>(
            find.byKey(const ValueKey('historyUsageConsentSwitch')),
          )
          .value,
      isTrue,
    );
  });
}

class _HistoryUsageConsentAuthRepository extends MockAuthRepository
    implements HistoryUsageConsentRepository {
  _HistoryUsageConsentAuthRepository({this.updateError});

  HistoryUsageConsent _consent = const HistoryUsageConsent(
    consented: true,
    policyVersion: 'privacy-v1',
    currentPolicyVersion: 'privacy-v1',
  );
  bool? lastRequestedConsent;
  final AuthException? updateError;

  @override
  Future<HistoryUsageConsent> getHistoryUsageConsent() async => _consent;

  @override
  Future<HistoryUsageConsent> updateHistoryUsageConsent({
    required bool consented,
    String? policyVersion,
  }) async {
    if (updateError case final error?) {
      throw error;
    }
    lastRequestedConsent = consented;
    _consent = HistoryUsageConsent(
      consented: consented,
      policyVersion: policyVersion ?? _consent.policyVersion,
      currentPolicyVersion: _consent.currentPolicyVersion,
    );
    return _consent;
  }
}
