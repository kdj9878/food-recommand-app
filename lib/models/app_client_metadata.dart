/// HTTP 요청에 사용할 앱 플랫폼과 설치 공개 버전
class AppClientMetadata {
  /// 패키지에서 읽은 플랫폼과 공개 버전으로 생성
  const AppClientMetadata({required this.platform, required this.version});

  /// 로그인 전 초기화하여 모든 기본 HTTP 클라이언트에서 공유하는 앱 정보
  static AppClientMetadata? current;

  /// ios 또는 android
  final String platform;

  /// 빌드 번호를 제외한 major.minor.patch
  final String version;
}

/// Backend와 동일한 형식으로 공개 앱 버전을 비교하는 값
class AppReleaseVersion implements Comparable<AppReleaseVersion> {
  AppReleaseVersion._(this._parts);
  final List<int> _parts;
  static final _format = RegExp(
    r'^(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})$',
  );

  /// 세 부분이 각각 9자리 이하인 버전 변환, 잘못된 값은 FormatException
  factory AppReleaseVersion.parse(String value) {
    if (!_format.hasMatch(value)) {
      throw const FormatException('Invalid app version');
    }
    return AppReleaseVersion._(value.split('.').map(int.parse).toList());
  }

  @override
  int compareTo(AppReleaseVersion other) {
    for (var i = 0; i < 3; i++) {
      final result = _parts[i].compareTo(other._parts[i]);
      if (result != 0) return result;
    }
    return 0;
  }
}
