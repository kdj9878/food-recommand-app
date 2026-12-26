import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../l10n/l10n.dart';
import '../repositories/api_client.dart';

/// 사용자 안내용 예외의 메시지 또는 작업에 맞는 [fallback] 안내
///
/// 예상하지 못한 예외의 원문 대신 [fallback]을 사용해 내부 오류 정보 노출 방지
String userErrorMessage(Object error, {String? fallback}) => switch (error) {
  ApiContentLanguageException() => appL10n.responseLanguageMismatch,
  ApiLanguageChangedException() => appL10n.languageRequestExpired,
  AuthException() => error.message,
  FoodApiException() => error.message,
  _ => fallback ?? appL10n.requestFailed,
};
