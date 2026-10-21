# 법적 문서 정적 사이트

`docs/privacy/`의 확정 Markdown을 단일 원문으로 사용해 `https://meochuri.xyz/legal/`에 게시할 정적 HTML을 생성한다.
`docs/support.md`에서는 앱 스토어에 제출할 `https://meochuri.xyz/support` 고객지원 페이지를 생성한다.

## 생성과 검증

```bash
python3 scripts/build_legal_site.py
python3 scripts/build_legal_site.py --check
python3 -m unittest scripts.tests.test_build_legal_site
```

생성 결과는 `legal-site/public/legal/`에 커밋한다. `manifest.json`의 `sha256`은 Markdown 파일의 UTF-8 원본 바이트를 기준으로 계산한다.

## 게시 계약

- 날짜가 포함된 URL은 해당 버전의 불변 원문으로 유지
- 날짜가 없는 대표 URL은 현재 시행 버전으로 교체 가능
- JavaScript, 쿠키, 분석 도구와 외부 자산을 사용하지 않는 정적 파일
- HTTPS, `text/html; charset=utf-8`, 접근 로그 보존기간 최소화 적용
- 운영 배포 시 GitHub Actions와 Systems Manager로 EC2의 `/opt/recommend-food/app/legal/`에 원자적으로 동기화
- Nginx 컨테이너에 EC2의 법적 문서 디렉터리를 `/var/www/meochuri/legal`로 읽기 전용 마운트
- `meochuri.xyz/legal/` 전용 Nginx server block에서 정적 문서 제공
- 같은 정적 배포 디렉터리의 고객지원 페이지를 `meochuri.xyz/support`로 제공
- `tls.sh`에서 `api.meochuri.xyz`와 `meochuri.xyz`를 포함하는 SAN 인증서 발급·갱신

원문을 변경하면 새 버전과 URL을 `documents.json`에 등록한다. 이미 게시한 날짜 URL의 내용을 바꾸지 않고 새 날짜 URL을 생성한다.
시행 예정 문서는 `current: false`로 등록해 날짜가 포함된 URL만 생성한다. 시행일 배포에서 이전
문서를 `current: false`로, 새 문서를 `current: true`로 바꿔 날짜 없는 대표 URL을 전환한다.
