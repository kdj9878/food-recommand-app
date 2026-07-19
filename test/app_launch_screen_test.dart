import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_bootstrap.dart';

void main() {
  testWidgets('앱 구동 화면에 브랜드와 진행 상태를 표시한다', (tester) async {
    await tester.pumpWidget(const MaterialApp(home: AppLaunchScreen()));

    expect(find.text('메추리'), findsOneWidget);
    expect(find.text('Menu Recommendation List'), findsOneWidget);
    expect(
      find.image(const AssetImage('assets/images/logo/launch_logo.png')),
      findsOneWidget,
    );
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
  });
}
