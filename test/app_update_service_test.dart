import 'dart:async';
import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:recommend_food_app/models/app_client_metadata.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/services/app_update_service.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  tearDown(() => AppClientMetadata.current = null);

  test('설치 최소 버전 경계 및 최신 버전 숫자 비교', () async {
    for (final (version, expected, required) in [
      ('1.9.9', '1.11.0', true),
      ('1.10.0', '1.11.0', false),
      ('1.10.1', '1.11.0', false),
      ('1.11.0', null, false),
      ('2.0.0', null, false),
    ]) {
      final update = await _service(version: version).checkForUpdate();
      expect(update?.version, expected);
      expect(update?.isRequired ?? false, required);
    }
  });

  test('인증 없는 플랫폼 정책 요청과 반복 조회', () async {
    final client = _Client((_) async => _policy());
    final service = _service(client: client);
    await service.checkForUpdate();
    await service.checkForUpdate();
    expect(client.requests, hasLength(2));
    expect(client.requests.first.accessToken, isNull);
    expect(client.requests.first.uri.path, '/api/app/version-policy');
    expect(client.requests.first.uri.queryParameters, {'platform': 'ios'});
  });

  test('정책 비활성화 204는 업데이트 없음', () async {
    final service = _service(
      client: _Client(
        (_) async => const ApiResponse(statusCode: 204, body: ''),
      ),
    );
    expect(await service.checkForUpdate(), isNull);
  });

  test('Android는 Google Play 주소 허용', () async {
    final update = await _service(
      platform: 'android',
      client: _Client(
        (_) async => _policy(
          url: 'https://play.google.com/store/apps/details?id=test.app',
        ),
      ),
    ).checkForUpdate();
    expect(update?.storeUrl.host, 'play.google.com');
  });

  for (final invalid in [
    '1',
    '1.0',
    '1.0.0+1',
    '1.0.0-beta',
    '-1.0.0',
    '01.0.0',
    '1000000000.0.0',
    '1.0.0\n',
    '',
  ]) {
    test('잘못된 공개 버전 $invalid 거부', () {
      expect(() => AppReleaseVersion.parse(invalid), throwsFormatException);
    });
  }

  test('버전 각 부분의 최댓값 및 같은 버전 비교', () {
    expect(
      AppReleaseVersion.parse(
        '999999999.0.0',
      ).compareTo(AppReleaseVersion.parse('999999999.0.0')),
      0,
    );
    expect(
      AppReleaseVersion.parse(
        '0.0.0',
      ).compareTo(AppReleaseVersion.parse('0.0.1')),
      lessThan(0),
    );
  });

  test('지원하지 않는 플랫폼 거부', () {
    expect(() => _service(platform: 'web'), throwsArgumentError);
  });

  for (final url in [
    'https://example.com/app',
    'http://apps.apple.com/app/id123',
    'https://play.google.com/store/apps/details?id=test.app',
    'https://user@apps.apple.com/app/id123',
    '',
  ]) {
    test('잘못된 iOS 스토어 주소 거부 $url', () async {
      await expectLater(
        _service(
          client: _Client((_) async => _policy(url: url)),
        ).checkForUpdate(),
        throwsFormatException,
      );
    });
  }

  test('최소 버전이 최신 버전보다 높은 정책 거부', () async {
    await expectLater(
      _service(
        client: _Client((_) async => _policy(minimum: '2.0.0')),
      ).checkForUpdate(),
      throwsFormatException,
    );
  });

  for (final response in [
    const ApiResponse(statusCode: 200, body: 'not json'),
    const ApiResponse(statusCode: 200, body: '{}'),
  ]) {
    test(
      '조회 실패 또는 잘못된 응답은 예외 전달 ${response.body} ${response.statusCode}',
      () async {
        await expectLater(
          _service(client: _Client((_) async => response)).checkForUpdate(),
          throwsFormatException,
        );
      },
    );
  }

  for (final status in [404, 426, 503]) {
    test('정책 API 실패의 HTTP 상태를 보존 $status', () async {
      await expectLater(
        _service(
          client: _Client(
            (_) async => ApiResponse(statusCode: status, body: ''),
          ),
        ).checkForUpdate(),
        throwsA(
          isA<AppVersionPolicyException>().having(
            (error) => error.statusCode,
            'statusCode',
            status,
          ),
        ),
      );
    });
  }

  test('플랫폼 패키지 정보로 공통 요청 메타데이터 초기화', () async {
    PackageInfo.setMockInitialValues(
      appName: 'test',
      packageName: 'test.app',
      version: '1.0.1',
      buildNumber: '1',
      buildSignature: '',
    );
    final service = await AppUpdateService.create(platform: 'ios');
    expect(service.metadata.version, '1.0.1');
    expect(AppClientMetadata.current?.platform, 'ios');
  });

  testWidgets('정책 조회는 5초 뒤 시간 초과', (tester) async {
    final pending = Completer<ApiResponse>();
    final check = _service(
      client: _Client((_) => pending.future),
    ).checkForUpdate();
    final assertion = expectLater(check, throwsA(isA<TimeoutException>()));
    await tester.pump(const Duration(seconds: 5));
    await assertion;
    pending.complete(_policy());
    await tester.pump();
  });
}

AppUpdateService _service({
  String version = '1.0.1',
  String platform = 'ios',
  ApiClient? client,
}) => AppUpdateService(
  metadata: AppClientMetadata(platform: platform, version: version),
  apiClient: client ?? _Client((_) async => _policy()),
);

ApiResponse _policy({
  String minimum = '1.10.0',
  String url = 'https://apps.apple.com/kr/app/id123',
}) => ApiResponse(
  statusCode: 200,
  body: jsonEncode({
    'latestVersion': '1.11.0',
    'minimumSupportedVersion': minimum,
    'storeUrl': url,
  }),
);

class _Client implements ApiClient {
  _Client(this.respond);
  final Future<ApiResponse> Function(ApiRequest) respond;
  final requests = <ApiRequest>[];
  @override
  Future<ApiResponse> send(ApiRequest request) {
    requests.add(request);
    return respond(request);
  }
}
