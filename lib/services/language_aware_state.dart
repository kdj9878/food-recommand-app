import 'package:flutter/widgets.dart';

import 'app_language_controller.dart';

/// 실제 콘텐츠 언어가 달라질 때 화면별 표현 상태를 무효화하는 공통 구독
mixin LanguageAwareState<T extends StatefulWidget> on State<T> {
  late int _languageGeneration;

  /// 비동기 조회를 시작할 때 보존할 현재 콘텐츠 요청 세대
  int get contentGeneration => AppLanguageController.instance.generation;

  /// 화면 생존 여부와 요청 당시 언어가 모두 유효한지 확인
  bool isCurrentContent(int generation) =>
      mounted && generation == contentGeneration;

  @override
  void initState() {
    super.initState();
    _languageGeneration = AppLanguageController.instance.generation;
    AppLanguageController.instance.addListener(_languageChanged);
  }

  void _languageChanged() {
    final next = AppLanguageController.instance.generation;
    if (next == _languageGeneration || !mounted) return;
    _languageGeneration = next;
    onLanguageChanged();
  }

  /// 기존 음식 표현·문서 선택을 폐기하고 필요한 화면 데이터를 재조회할 콜백
  ///
  /// 선택 모드만 달라지고 유효 언어가 같으면 호출하지 않음
  void onLanguageChanged();

  @override
  void dispose() {
    AppLanguageController.instance.removeListener(_languageChanged);
    super.dispose();
  }
}
