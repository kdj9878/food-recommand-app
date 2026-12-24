import 'dart:async';

import 'package:flutter/widgets.dart';

import 'app/app_bootstrap.dart';
import 'app/app_language_bootstrap.dart';
import 'app/app_constants.dart';
import 'widgets/app_version_gate.dart';

/// 음식 추천 Flutter 앱을 시작.
Future<void> main() async {
  final binding = WidgetsFlutterBinding.ensureInitialized();
  binding.deferFirstFrame();

  try {
    await _cacheLaunchImage();
  } finally {
    runApp(
      AppLanguageBootstrap(
        child: AppVersionGate(builder: (_) => const AppBootstrap()),
      ),
    );
    binding.allowFirstFrame();
  }
}

/// 네이티브 구동 화면을 제거하기 전에 Flutter 구동 이미지를 디코딩.
Future<void> _cacheLaunchImage() async {
  const provider = AssetImage(AppAssets.launchLogo);
  final stream = provider.resolve(ImageConfiguration.empty);
  final completer = Completer<void>();
  late final ImageStreamListener listener;

  listener = ImageStreamListener(
    (_, _) => completer.complete(),
    onError: (_, _) => completer.complete(),
  );
  stream.addListener(listener);

  try {
    await completer.future.timeout(const Duration(seconds: 3));
  } on TimeoutException {
    // 이미지 문제로 앱 시작 자체가 멈추지 않도록 제한 시간 후 진행
  } finally {
    stream.removeListener(listener);
  }
}
