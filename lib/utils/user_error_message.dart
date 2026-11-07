import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';

/// 사용자 안내용 예외의 메시지 또는 작업에 맞는 [fallback] 안내
///
/// 예상하지 못한 예외의 원문 대신 [fallback]을 사용해 내부 오류 정보 노출 방지
String userErrorMessage(
  Object error, {
  String fallback = '요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
}) => switch (error) {
  AuthException() => error.message,
  FoodApiException() => error.message,
  _ => fallback,
};
