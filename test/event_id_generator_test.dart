import 'dart:math';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/utils/event_id_generator.dart';

void main() {
  test('UUID v4 형식의 이벤트 멱등 키를 생성', () {
    final eventId = generateEventId(Random(1));

    expect(
      eventId,
      matches(
        RegExp(
          r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-'
          r'[89ab][0-9a-f]{3}-[0-9a-f]{12}$',
        ),
      ),
    );
  });
}
