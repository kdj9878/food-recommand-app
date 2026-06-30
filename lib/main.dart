import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'app/recommend_food_app.dart';
import 'config/app_env.dart';
import 'config/api_config.dart';
import 'repositories/api_auth_repository.dart';
import 'repositories/api_food_repository.dart';
import 'repositories/google_sign_in_authenticator.dart';

/// 음식 추천 Flutter 앱을 시작합니다.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final env = await AppEnv.load();
  final apiConfig = ApiConfig(baseUrl: env.apiBaseUrl);
  await SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
  runApp(
    RecommendFoodApp(
      foodRepository: ApiFoodRepository(apiConfig: apiConfig),
      authRepository: ApiAuthRepository(
        apiConfig: apiConfig,
        authenticator: GoogleSignInAuthenticator(
          clientId: env.googleClientId,
          serverClientId: env.googleServerClientId,
        ),
      ),
    ),
  );
}
