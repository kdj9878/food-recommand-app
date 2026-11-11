import 'dart:convert';

import '../config/api_config.dart';
import '../config/api_constants.dart';
import '../models/release_note.dart';
import 'api_client.dart';

/// 공개 업데이트 조회 경계
abstract interface class ReleaseNotesRepository {
  /// [cursor]가 없으면 첫 페이지, 있으면 직전 응답에 이어지는 페이지 조회
  ///
  /// 인증 없이 상세 변경까지 조회하며, 통신·응답 오류는 예외로 전달
  Future<ReleaseNotesPage> fetch({String? cursor});
}

/// 서비스 업데이트 API 구현
class ApiReleaseNotesRepository implements ReleaseNotesRepository {
  /// 환경 설정과 교체 가능한 HTTP 클라이언트로 생성
  const ApiReleaseNotesRepository({
    ApiConfig apiConfig = const ApiConfig(),
    ApiClient apiClient = const IoApiClient(),
  }) : _apiConfig = apiConfig,
       _apiClient = apiClient;

  final ApiConfig _apiConfig;
  final ApiClient _apiClient;

  @override
  Future<ReleaseNotesPage> fetch({String? cursor}) async {
    final response = await _apiClient.send(
      ApiRequest(
        method: ApiHttpMethod.get,
        uri: Uri.parse(
          '${_apiConfig.baseUrl}/api/updates',
        ).replace(queryParameters: {'size': '20', 'cursor': ?cursor}),
      ),
    );
    if (response.statusCode != 200) {
      throw const FormatException('Unable to load release notes');
    }
    final json = _object(jsonDecode(response.body));
    final next = json['nextCursor'];
    if (next != null && (next is! String || next.isEmpty)) {
      throw const FormatException('Invalid update cursor');
    }
    final items = _list(json['items']).map((value) {
      final item = _object(value);
      final id = item['id'];
      final version = item['appVersion'];
      if (id is! int ||
          id <= 0 ||
          (version != null && (version is! String || version.trim().isEmpty))) {
        throw const FormatException('Invalid update');
      }
      final publishedAt = _string(item['publishedAt']);
      if (!publishedAt.endsWith('Z')) {
        throw const FormatException('Expected UTC publication time');
      }
      return ReleaseNote(
        id: id,
        title: _string(item['title']),
        appVersion: version as String?,
        publishedAt: DateTime.parse(publishedAt).toUtc(),
        changes: List.unmodifiable(
          _list(item['changes']).map((value) {
            final change = _object(value);
            return ReleaseChange(
              category: _string(change['category']),
              description: _string(change['description']),
            );
          }),
        ),
      );
    }).toList();
    return ReleaseNotesPage(
      items: List.unmodifiable(items),
      nextCursor: next as String?,
    );
  }

  Map<String, dynamic> _object(Object? value) {
    if (value is Map<String, dynamic>) return value;
    throw const FormatException('Expected object');
  }

  List<dynamic> _list(Object? value) {
    if (value is List) return value;
    throw const FormatException('Expected list');
  }

  String _string(Object? value) {
    if (value is String && value.trim().isNotEmpty) return value;
    throw const FormatException('Expected text');
  }
}
