import 'package:flutter/widgets.dart';

import '../services/app_language_controller.dart';
import 'generated/app_localizations.dart';

export 'generated/app_localizations.dart';

/// BuildContext를 사용하지 않는 컨트롤러·저장소의 현재 언어 메시지
AppLocalizations get appL10n =>
    lookupAppLocalizations(AppLanguageController.instance.locale);

/// 화면 언어 변경을 의존성으로 구독하는 문자열 접근
extension LocalizedBuildContext on BuildContext {
  /// 현재 화면의 문자열. 독립 위젯 테스트에서 delegate가 없으면 기기 선택값 사용
  AppLocalizations get l10n => AppLocalizations.of(this) ?? appL10n;
}
