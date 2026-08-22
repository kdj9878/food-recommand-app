import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_bootstrap.dart';

void main() {
  testWidgets('앱 구동 화면에 네이티브 화면과 같은 브랜드 이미지를 표시', (tester) async {
    await tester.pumpWidget(const MaterialApp(home: AppLaunchScreen()));

    expect(
      find.image(const AssetImage('assets/images/logo/launch_logo.png')),
      findsOneWidget,
    );
    expect(find.byType(CircularProgressIndicator), findsNothing);
  });
}
