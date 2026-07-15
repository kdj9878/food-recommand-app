import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/screens/app_configuration_failure_screen.dart';

void main() {
  testWidgets('설정 오류 화면에는 재시도 버튼을 표시하지 않는다', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: AppConfigurationFailureScreen(message: '앱 설정 오류'),
      ),
    );

    expect(find.text('앱 설정 오류'), findsOneWidget);
    expect(find.text('다시 시도'), findsNothing);
  });
}
