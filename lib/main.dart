import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'app/recommend_food_app.dart';
import 'repositories/api_food_repository.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
  runApp(const RecommendFoodApp(foodRepository: ApiFoodRepository()));
}
