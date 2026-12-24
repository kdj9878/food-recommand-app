import 'dart:async';
import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late AppLanguageController language;
  late HttpServer server;
  late IoApiClient client;
  setUp(() async {
    // 위젯 테스트용 HTTP 400 대체 대신 실제 loopback 서버 사용
    HttpOverrides.global = null;
    SharedPreferencesAsyncPlatform.instance = LanguageTestPreferences();
    language = AppLanguageController(deviceLocales: () => [const Locale('ko')]);
    await language.initialize();
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    client = IoApiClient(languageController: language);
  });
  tearDown(() async {
    language.dispose();
    await server.close(force: true);
  });
  ApiRequest request({
    String? fixedLanguage,
    ApiHttpMethod method = ApiHttpMethod.get,
  }) => ApiRequest(
    method: method,
    uri: Uri.parse('http://${server.address.address}:${server.port}/api/foods'),
    languageCode: fixedLanguage,
  );

  test('언어 헤더 전달과 명시적으로 고정한 요청 언어 유지', () async {
    final received = <String?>[];
    server.listen((incoming) async {
      final code = incoming.headers.value(HttpHeaders.acceptLanguageHeader);
      received.add(code);
      incoming.response.headers.set(HttpHeaders.contentLanguageHeader, code!);
      incoming.response.write('ok');
      await incoming.response.close();
    });
    await client.send(request());
    await language.select('ja');
    await client.send(request());
    await client.send(request(fixedLanguage: 'ko'));
    expect(received, ['ko', 'ja', 'ko']);
  });

  test('응답 언어가 다르면 성공 본문도 사용하지 않음', () async {
    server.listen((incoming) async {
      incoming.response.headers.set(HttpHeaders.contentLanguageHeader, 'ja');
      incoming.response.write('different language');
      await incoming.response.close();
    });
    await expectLater(
      client.send(request()),
      throwsA(isA<ApiContentLanguageException>()),
    );
  });

  test('진행 중 언어가 바뀐 조회는 응답을 폐기', () async {
    final received = Completer<void>();
    final release = Completer<void>();
    server.listen((incoming) async {
      received.complete();
      await release.future;
      incoming.response.headers.set(HttpHeaders.contentLanguageHeader, 'ko');
      await incoming.response.close();
    });
    final response = client.send(request());
    final assertion = expectLater(
      response,
      throwsA(isA<ApiLanguageChangedException>()),
    );
    await received.future;
    await language.select('ja');
    release.complete();
    await assertion;
  });

  test('이미 의미가 확정된 쓰기 응답은 언어 변경만으로 재전송하지 않음', () async {
    final received = Completer<void>();
    final release = Completer<void>();
    server.listen((incoming) async {
      received.complete();
      await release.future;
      incoming.response.headers.set(HttpHeaders.contentLanguageHeader, 'ko');
      await incoming.response.close();
    });
    final response = client.send(request(method: ApiHttpMethod.post));
    await received.future;
    await language.select('ja');
    release.complete();
    expect((await response).statusCode, 200);
  });
}
