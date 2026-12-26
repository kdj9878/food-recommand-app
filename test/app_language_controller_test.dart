import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late LanguageTestPreferences store;
  late List<Locale> deviceLocales;
  late AppLanguageController controller;
  setUp(() {
    store = LanguageTestPreferences();
    SharedPreferencesAsyncPlatform.instance = store;
    deviceLocales = [
      const Locale('en', 'US'),
      const Locale('ja', 'JP'),
      const Locale('ko'),
    ];
    controller = AppLanguageController(deviceLocales: () => deviceLocales);
  });
  tearDown(() => controller.dispose());

  test('시스템 목록의 첫 지원 언어를 선택하고 미지원 언어는 한국어 사용', () async {
    await controller.initialize();
    expect(controller.languageCode, 'ja');
    expect(controller.selectedLanguage, isNull);
    deviceLocales = [const Locale('en'), const Locale('fr')];
    controller.didChangeLocales(deviceLocales);
    expect(controller.languageCode, 'ko');
    expect(controller.generation, 1);
  });

  test('수동 선택은 재시작과 OS 변경에도 유지하며 시스템 복귀는 선택 키만 삭제', () async {
    await controller.initialize();
    await controller.select('ko');
    await SharedPreferencesAsync().setString(
      'unrelated_account_data',
      'preserved',
    );
    deviceLocales = [const Locale('ja')];
    controller.didChangeLocales(deviceLocales);
    expect(controller.languageCode, 'ko');
    final restarted = AppLanguageController(deviceLocales: () => deviceLocales);
    addTearDown(restarted.dispose);
    await restarted.initialize();
    expect(restarted.selectedLanguage, 'ko');
    await restarted.select(null);
    expect(restarted.languageCode, 'ja');
    expect(
      await SharedPreferencesAsync().getString(
        AppLanguageController.preferenceKey,
      ),
      isNull,
    );
    expect(
      await SharedPreferencesAsync().getString('unrelated_account_data'),
      'preserved',
    );
  });

  test('알 수 없는 저장값과 빈 기기 언어 목록은 기본 정책으로 해석', () async {
    await SharedPreferencesAsync().setString(
      AppLanguageController.preferenceKey,
      'fr',
    );
    deviceLocales = [];
    await controller.initialize();
    expect(controller.selectedLanguage, isNull);
    expect(controller.languageCode, 'ko');
    await expectLater(controller.select('en'), throwsArgumentError);
  });

  test('유효 언어가 같으면 선택 모드 변경과 저장으로 요청 세대를 증가시키지 않음', () async {
    await controller.initialize();
    final generation = controller.generation;
    await controller.select('ja');
    expect(controller.selectedLanguage, 'ja');
    expect(controller.generation, generation);
    await controller.select('ja');
    expect(controller.generation, generation);
    await controller.select(null);
    expect(controller.selectedLanguage, isNull);
    expect(controller.generation, generation);
  });

  test('쓰기·삭제 실패는 선택과 실제 언어를 바꾸지 않고 재시도 가능', () async {
    await controller.initialize();
    final generation = controller.generation;
    store.failWrite = true;
    await expectLater(controller.select('ko'), throwsStateError);
    expect(controller.selectedLanguage, isNull);
    expect(controller.languageCode, 'ja');
    expect(controller.generation, generation);
    expect(controller.isSaving, isFalse);
    store.failWrite = false;
    await controller.select('ko');
    store.failRemove = true;
    await expectLater(controller.select(null), throwsStateError);
    expect(controller.selectedLanguage, 'ko');
    expect(controller.languageCode, 'ko');
  });

  test('저장 완료 전에는 기존 언어 유지, 중복 선택은 무시', () async {
    await controller.initialize();
    store.pendingWrite = Completer<void>();
    final saving = controller.select('ko');
    expect(controller.isSaving, isTrue);
    expect(controller.languageCode, 'ja');
    await controller.select('ja');
    store.pendingWrite!.complete();
    await saving;
    expect(controller.languageCode, 'ko');
  });

  test('초기 읽기 실패는 호출자에 전달하고 복구 뒤 정상 초기화', () async {
    store.failRead = true;
    await expectLater(controller.initialize(), throwsStateError);
    store.failRead = false;
    await controller.initialize();
    expect(controller.languageCode, 'ja');
  });
}
