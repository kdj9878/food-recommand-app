import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/release_notes_repository.dart';

void main() {
  Map<String, Object?> item() => {
    'id': 1,
    'title': '추천 개선',
    'appVersion': null,
    'publishedAt': '2026-11-11T15:00:00Z',
    'changes': [
      {'category': 'APP', 'description': '앱 개선'},
      {'category': 'SERVER', 'description': '추천 개선'},
      {'category': 'FOOD', 'description': '음식 추가'},
      {'category': 'FUTURE', 'description': '새 영역'},
    ],
  };

  test('인증 없이 상세 목록 조회와 URL 인코딩된 후속 커서 전달', () async {
    final client = _Client();
    final repository = ApiReleaseNotesRepository(
      apiConfig: const ApiConfig(baseUrl: 'https://example.test'),
      apiClient: client,
    );
    client.body = jsonEncode({
      'items': [item()],
      'nextCursor': 'a+/=',
    });
    final first = await repository.fetch();
    expect(client.request!.uri.path, '/api/updates');
    expect(client.request!.method, ApiHttpMethod.get);
    expect(client.request!.accessToken, isNull);
    expect(client.request!.uri.queryParameters, {'size': '20'});
    expect(first.items.single.appVersion, isNull);
    expect(first.items.single.publishedAt.isUtc, isTrue);
    expect(first.items.single.changes.map((change) => change.label), [
      '앱',
      '서버',
      '음식',
      '변경',
    ]);
    expect(first.items.single.changes.last.description, '새 영역');
    client.body = jsonEncode({
      'items': [
        {...item(), 'appVersion': '1.0.3'},
      ],
      'nextCursor': null,
    });
    final last = await repository.fetch(cursor: first.nextCursor);
    expect(client.request!.uri.queryParameters['cursor'], 'a+/=');
    expect(last.items.single.appVersion, '1.0.3');
    expect(last.nextCursor, isNull);
    client.body = '{"items":[],"nextCursor":null}';
    expect((await repository.fetch()).items, isEmpty);
  });

  test('잘못된 HTTP 응답과 JSON 계약을 거부', () async {
    final client = _Client();
    final repository = ApiReleaseNotesRepository(apiClient: client);
    for (final status in [204, 400, 426, 500]) {
      client.status = status;
      await expectLater(repository.fetch(), throwsFormatException);
    }
    client.status = 200;
    final malformed = [
      'invalid-json',
      jsonEncode([]),
      jsonEncode({'items': {}}),
      jsonEncode({
        'items': [null],
      }),
      for (final field in ['id', 'title', 'publishedAt', 'changes'])
        jsonEncode({
          'items': [
            {...item(), field: null},
          ],
        }),
      for (final override in [
        {'id': 0},
        {'id': '1'},
        {'title': ' '},
        {'appVersion': 1},
        {'appVersion': ''},
        {'publishedAt': 'invalidZ'},
        {'publishedAt': '2026-11-12T00:00:00'},
        {
          'changes': ['invalid'],
        },
        {
          'changes': [
            {'category': null, 'description': '설명'},
          ],
        },
        {
          'changes': [
            {'category': 'APP', 'description': null},
          ],
        },
      ])
        jsonEncode({
          'items': [
            {...item(), ...override},
          ],
        }),
      for (final next in ['', 1]) jsonEncode({'items': [], 'nextCursor': next}),
    ];
    for (final body in malformed) {
      client.body = body;
      await expectLater(
        repository.fetch(),
        throwsFormatException,
        reason: body,
      );
    }
  });

  test('연결 오류는 호출자가 재시도할 수 있도록 전달', () async {
    final client = _Client()..error = const ApiConnectionException('offline');
    await expectLater(
      ApiReleaseNotesRepository(apiClient: client).fetch(),
      throwsA(isA<ApiConnectionException>()),
    );
  });
}

class _Client implements ApiClient {
  String body = '';
  int status = 200;
  Object? error;
  ApiRequest? request;

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    this.request = request;
    if (error case final value?) throw value;
    return ApiResponse(statusCode: status, body: body);
  }
}
