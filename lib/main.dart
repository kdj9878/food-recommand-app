import 'package:flutter/material.dart';

import 'app/recommend_food_app.dart';
import 'repositories/api_food_repository.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
void main() {
  runApp(const RecommendFoodApp(foodRepository: ApiFoodRepository()));
}
