/// 개인정보 동의·고지 문서 유형.
enum ConsentType {
  /// 서비스 이용약관.
  serviceTerms('SERVICE_TERMS'),

  /// 계정·서비스 제공을 위한 개인정보 처리 문서.
  privacyProcessing('PRIVACY_PROCESSING'),

  /// 검색·행동 이력의 개인화 추천 활용 동의.
  historyUsage('HISTORY_USAGE'),

  /// 맞춤형 광고와 광고 식별자 활용 동의.
  personalizedAds('PERSONALIZED_ADS'),

  /// Google 계정 성별·출생연도 활용 동의.
  googleProfile('GOOGLE_PROFILE'),

  /// 오류·진단 데이터 처리 동의.
  crashDiagnostics('CRASH_DIAGNOSTICS');

  /// API 문서 유형 식별자 [id]에 대응하는 열거 값 정의.
  const ConsentType(this.id);

  /// API에서 사용하는 문서 유형 식별자.
  final String id;

  /// API 식별자 [id]에 대응하는 문서 유형 조회.
  ///
  /// 지원하지 않는 식별자이면 `null` 반환.
  static ConsentType? tryParse(String id) {
    for (final type in values) {
      if (type.id == id) {
        return type;
      }
    }
    return null;
  }
}
