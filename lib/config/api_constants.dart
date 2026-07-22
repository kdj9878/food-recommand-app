/// API 요청에서 사용할 수 있는 HTTP 메서드입니다.
enum ApiHttpMethod {
  get('GET'),
  post('POST'),
  patch('PATCH'),
  delete('DELETE');

  const ApiHttpMethod(this.value);

  final String value;
}
