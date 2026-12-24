import '../l10n/l10n.dart';

/// API 응답 JSON 객체에서 값을 안전하게 꺼내는 공통 파서.
class ApiResponseParser {
  /// [json]에서 [key]에 해당하는 비어 있지 않은 문자열을 반환.
  ///
  /// 값이 없거나 문자열이 아니면 [errorMessage]를 가진
  /// [ApiResponseFormatException]을 던짐
  static String requiredString(
    Map<String, Object?> json,
    String key, {
    String? errorMessage,
  }) {
    final value = optionalString(json, key);
    if (value != null) {
      return value;
    }
    throw ApiResponseFormatException(errorMessage ?? appL10n.requestFailed);
  }

  /// [json]에서 [key]에 해당하는 비어 있지 않은 문자열을 반환.
  ///
  /// 값이 없거나 문자열이 아니거나 빈 문자열이면 `null`을 반환.
  static String? optionalString(Map<String, Object?> json, String key) {
    final value = json[key];
    if (value is String && value.isNotEmpty) {
      return value;
    }
    return null;
  }
}

/// API 응답 형식이 기대와 다를 때 발생.
class ApiResponseFormatException implements Exception {
  /// 응답 형식 예외를 생성
  const ApiResponseFormatException(this.message);

  /// 사용자에게 표시할 메시지.
  final String message;

  @override
  String toString() => message;
}
