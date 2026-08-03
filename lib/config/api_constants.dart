/// API 요청에서 사용할 수 있는 HTTP 메서드입니다.
enum ApiHttpMethod {
  /// 리소스 조회
  get('GET'),

  /// 리소스 생성 또는 명령 실행
  post('POST'),

  /// 리소스 일부 변경
  patch('PATCH'),

  /// 리소스 전체 상태를 멱등하게 변경
  put('PUT'),

  /// 리소스 삭제
  delete('DELETE');

  const ApiHttpMethod(this.value);

  /// HTTP 요청에 사용하는 메서드 문자열
  final String value;
}
