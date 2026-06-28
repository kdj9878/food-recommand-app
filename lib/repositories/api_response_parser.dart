/// API 응답 JSON 객체에서 값을 안전하게 꺼내는 공통 파서입니다.
class ApiResponseParser {
  /// 문자열 필드를 필수로 읽습니다.
  static String requiredString(
    Map<String, Object?> json,
    String key, {
    String errorMessage = 'API 응답 형식이 올바르지 않습니다.',
  }) {
    final value = optionalString(json, key);
    if (value != null) {
      return value;
    }
    throw ApiResponseFormatException(errorMessage);
  }

  /// 문자열 필드를 선택적으로 읽습니다.
  static String? optionalString(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is String && value.isNotEmpty) {
      return value;
    }
    return null;
  }
}

/// API 응답 형식이 기대와 다를 때 발생합니다.
class ApiResponseFormatException implements Exception {
  /// 응답 형식 예외를 만듭니다.
  const ApiResponseFormatException(this.message);

  /// 사용자에게 표시할 메시지입니다.
  final String message;

  @override
  String toString() => message;
}
