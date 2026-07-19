import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_bootstrap.dart';

void main() {
  testWidgets('앱 구동 화면에 브랜드와 진행 상태를 표시한다', (tester) async {
    await tester.pumpWidget(const MaterialApp(home: AppLaunchScreen()));

    expect(find.text('오늘 뭐 먹지'), findsOneWidget);
    expect(find.text('오늘의 메뉴를 골라드릴게요'), findsOneWidget);
    expect(
      find.image(const AssetImage('assets/images/logo/launch_logo.png')),
      findsOneWidget,
    );
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
  });
}
