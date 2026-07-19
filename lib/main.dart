import 'package:flutter/widgets.dart';

import 'app/app_bootstrap.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const AppBootstrap());
}
