import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Flutter 앱 시작 시 로드하는 env 설정입니다.
class AppEnv {
  /// env 값을 만듭니다.
  const AppEnv(this._values);

  /// `.env` 파일을 asset에서 읽습니다.
  static Future<AppEnv> load({String path = '.env'}) async {
    try {
      final content = await rootBundle.loadString(path);
      return AppEnv(_parse(content));
    } on FlutterError {
      return const AppEnv({});
    }
  }

  final Map<String, String> _values;

  /// Google OAuth 클라이언트 ID입니다.
  String get googleClientId => _values['GOOGLE_CLIENT_ID'] ?? '';

  /// 서버 검증용 Google OAuth 클라이언트 ID입니다.
  String get googleServerClientId => _values['GOOGLE_SERVER_CLIENT_ID'] ?? '';

  /// 백엔드 API 기본 URL입니다.
  String get apiBaseUrl => _values['API_BASE_URL'] ?? '';

  static Map<String, String> _parse(String content) {
    final values = <String, String>{};
    for (final rawLine in content.split('\n')) {
      final line = rawLine.trim();
      if (line.isEmpty || line.startsWith('#')) {
        continue;
      }

      final separatorIndex = line.indexOf('=');
      if (separatorIndex <= 0) {
        continue;
      }

      final key = line.substring(0, separatorIndex).trim();
      final value = line.substring(separatorIndex + 1).trim();
      values[key] = _unquote(value);
    }
    return values;
  }

  static String _unquote(String value) {
    if (value.length < 2) {
      return value;
    }
    final startsWithSingleQuote = value.startsWith("'");
    final startsWithDoubleQuote = value.startsWith('"');
    if ((startsWithSingleQuote && value.endsWith("'")) ||
        (startsWithDoubleQuote && value.endsWith('"'))) {
      return value.substring(1, value.length - 1);
    }
    return value;
  }
}
