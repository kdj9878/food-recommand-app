import 'package:flutter/foundation.dart';

import 'api_config.dart';

/// 개발·프로파일 Backend 요청에만 적용하는 명시적 HTTP 프록시 설정
class DevelopmentApiProxy {
  /// [address] 미지정 시 빌드 인자 `API_PROXY` 사용, 빈 문자열은 직접 연결
  const DevelopmentApiProxy({String? address}) : _address = address;

  static const _configuredAddress = String.fromEnvironment('API_PROXY');
  final String? _address;

  /// `HttpClient.findProxy`에 전달할 프록시 지시문 또는 직접 연결 시 `null`
  ///
  /// 주소는 `host:port` 또는 `http://host:port` 형식. 잘못된 개발 설정은
  /// [AppConfigurationException], 릴리스는 입력과 관계없이 직접 연결
  String? resolve({bool releaseMode = kReleaseMode}) {
    if (releaseMode) return null;
    final address = (_address ?? _configuredAddress).trim();
    if (address.isEmpty) return null;
    final uri = Uri.tryParse(
      address.contains('://') ? address : 'http://$address',
    );
    if (uri == null ||
        uri.scheme != 'http' ||
        uri.host.isEmpty ||
        !uri.hasPort ||
        uri.port < 1 ||
        uri.port > 65535 ||
        uri.userInfo.isNotEmpty ||
        (uri.path.isNotEmpty && uri.path != '/') ||
        uri.hasQuery ||
        uri.hasFragment ||
        RegExp(r'\s').hasMatch(address)) {
      throw const AppConfigurationException(
        'API_PROXY must be an HTTP proxy host:port without credentials or a path.',
      );
    }
    final host = uri.host.contains(':') ? '[${uri.host}]' : uri.host;
    return 'PROXY $host:${uri.port}';
  }
}
