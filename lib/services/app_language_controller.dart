import 'dart:ui';

import 'package:flutter/widgets.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// 기기별 언어 선택을 저장하고 실제 표시 언어와 요청 세대를 관리하는 컨트롤러
class AppLanguageController extends ChangeNotifier with WidgetsBindingObserver {
  /// 저장소와 기기의 선호 언어 목록을 교체할 수 있는 언어 컨트롤러 생성
  AppLanguageController({
    SharedPreferencesAsync? preferences,
    List<Locale> Function()? deviceLocales,
  }) : _preferences = preferences,
       _deviceLocales =
           deviceLocales ?? (() => PlatformDispatcher.instance.locales) {
    _locale = _resolve();
  }

  /// 앱 전체 UI와 HTTP 요청이 공유하는 기기 언어 상태
  static final instance = AppLanguageController();

  /// 로그인·계정 초기화와 독립적으로 보존할 기기 설정 키
  static const preferenceKey = 'app_language_override';

  SharedPreferencesAsync? _preferences;
  SharedPreferencesAsync get _store =>
      _preferences ??= SharedPreferencesAsync();
  final List<Locale> Function() _deviceLocales;
  String? _override;
  late Locale _locale;
  bool _saving = false;
  bool _observing = false;
  int _generation = 0;

  /// null이면 시스템 설정, 그 외에는 ko 또는 ja인 수동 선택값
  String? get selectedLanguage => _override;

  /// 시스템 설정 또는 수동 선택으로 결정한 실제 표시 언어
  Locale get locale => _locale;

  /// UI 및 HTTP 콘텐츠에 사용할 ko 또는 ja
  String get languageCode => _locale.languageCode;

  /// 실제 언어가 달라질 때만 증가하는 콘텐츠 요청 세대
  int get generation => _generation;

  /// 저장 중 중복 선택을 비활성화할 상태
  bool get isSaving => _saving;

  /// 최초 정책 요청과 텍스트 화면 전에 저장한 선택값을 복원하는 작업
  ///
  /// 알 수 없는 저장값은 시스템 설정으로 해석하며 읽기 실패는 호출자에 전달
  Future<void> initialize() async {
    final saved = await _store.getString(preferenceKey);
    _override = saved == 'ko' || saved == 'ja' ? saved : null;
    _applyLocale();
    if (!_observing) {
      WidgetsBinding.instance.addObserver(this);
      _observing = true;
    }
    notifyListeners();
  }

  /// 저장 성공 후에만 [language] 선택값과 화면·요청 언어를 함께 전환하는 작업
  ///
  /// null은 시스템 설정이며 ko·ja만 수동 지정 가능
  /// 저장 실패 시 기존 선택과 요청 세대 유지, 저장 중 중복 호출 무시
  Future<void> select(String? language) async {
    if (language != null && language != 'ko' && language != 'ja') {
      throw ArgumentError.value(language, 'language');
    }
    if (_saving || _override == language) return;
    _saving = true;
    notifyListeners();
    try {
      if (language == null) {
        await _store.remove(preferenceKey);
      } else {
        await _store.setString(preferenceKey, language);
      }
      _override = language;
      _applyLocale();
    } finally {
      _saving = false;
      notifyListeners();
    }
  }

  Locale _resolve() {
    if (_override != null) return Locale(_override!);
    for (final locale in _deviceLocales()) {
      if (locale.languageCode == 'ko' || locale.languageCode == 'ja') {
        return Locale(locale.languageCode);
      }
    }
    return const Locale('ko');
  }

  void _applyLocale() {
    final next = _resolve();
    if (next == _locale) return;
    _locale = next;
    _generation++;
  }

  @override
  void didChangeLocales(List<Locale>? locales) {
    final before = _generation;
    _applyLocale();
    if (before != _generation) notifyListeners();
  }

  @override
  void dispose() {
    if (_observing) WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }
}
