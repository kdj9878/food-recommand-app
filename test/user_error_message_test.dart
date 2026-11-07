import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/food_repository.dart';
import 'package:recommend_food_app/utils/user_error_message.dart';

void main() {
  test('사용자 안내용 예외의 메시지는 보존', () {
    expect(userErrorMessage(const AuthException('로그인 안내')), '로그인 안내');
    expect(userErrorMessage(const FoodApiException('추천 안내')), '추천 안내');
    expect(
      userErrorMessage(const SessionExpiredAuthException()),
      '다시 로그인이 필요해요. 로그인 후 이용해 주세요.',
    );
  });

  test('예상하지 못한 오류는 내부 정보 대신 기본 또는 작업별 안내 표시', () {
    final error = StateError('internal-sensitive-reason');
    expect(userErrorMessage(error), '요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.');
    expect(userErrorMessage(error, fallback: '검색 안내'), '검색 안내');
  });
}
