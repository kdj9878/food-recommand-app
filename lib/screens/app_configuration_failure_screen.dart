import 'package:flutter/material.dart';

/// 재시도로 복구할 수 없는 앱 설정 오류를 표시.
class AppConfigurationFailureScreen extends StatelessWidget {
  /// 사용자 표시용 [message]를 포함하는 앱 설정 오류 화면 생성
  const AppConfigurationFailureScreen({required this.message, super.key});

  /// 사용자에게 표시할 앱 설정 오류 메시지
  final String message;

  @override
  Widget build(BuildContext context) {
    return Scaffold(body: Center(child: Text(message)));
  }
}
