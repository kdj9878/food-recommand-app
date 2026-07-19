import 'package:flutter/material.dart';

/// 앱 전역에서 공유하는 표시 문자열입니다.
abstract final class AppStrings {
  /// 앱 이름과 메인 화면 제목입니다.
  static const title = '오늘 뭐 먹지';

  /// 메인 화면의 추천 영역 라벨입니다.
  static const recommendationLabel = '추천 음식';
}

/// 앱 전역에서 공유하는 asset 경로입니다.
abstract final class AppAssets {
  /// 추천 음식 앱 로고 이미지입니다.
  static const logo = 'assets/images/logo/logo.png';

  /// 앱 구동 화면에 맞게 투명 여백을 정리한 로고 이미지입니다.
  static const launchLogo = 'assets/images/logo/launch_logo.png';
}

/// 앱 전역에서 공유하는 색상 값입니다.
abstract final class AppColors {
  /// 앱 기본 배경색입니다.
  static const background = Color(0xFFF7F2EA);

  /// 주요 텍스트 색상입니다.
  static const ink = Color(0xFF211F1B);

  /// 흐린 보조 텍스트 색상입니다.
  static const muted = Color(0xFF70675D);

  /// 경계선 색상입니다.
  static const border = Color(0xFFE3DCD1);

  /// 얇은 구분선 색상입니다.
  static const divider = Color(0xFFEDE6DB);

  /// 선택되지 않은 추천 페이지 인디케이터 색상입니다.
  static const indicatorInactive = Color(0xFFD6CBBE);

  /// 브랜드 강조 색상입니다.
  static const accent = Color.fromRGBO(217, 73, 37, 34);

  /// 추천 라벨에 쓰는 진한 강조 색상입니다.
  static const accentDark = Color(0xFFA83A22);
}
