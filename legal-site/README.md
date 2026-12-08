# 법적 문서 정적 사이트

`docs/privacy/`의 확정 Markdown을 단일 원문으로 사용해 `https://meochuri.xyz/legal/`에 게시할 정적 HTML을 생성한다.
`docs/support.md`에서는 앱 스토어에 제출할 `https://meochuri.xyz/support` 고객지원 페이지를 생성한다.
`website-draft/index.html`은 메추리 개발자 웹사이트의 편집 원본이며, `https://meochuri.xyz/`에서 제공한다.
생성 시 HTML, 실제 참조 이미지와 `app-ads.txt`를 `public/legal/developer/`에 포함한다. 해당 디렉터리는 직접 편집하지 않는다.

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
- 루트 `/`는 개발자 소개 페이지, `/assets/`는 해당 페이지의 이미지 제공
- `/app-ads.txt`는 개발자 사이트의 광고 판매자 인증 파일을 `text/plain; charset=utf-8`로 제공
- `website-draft/` 변경도 기존 `main` 배포 워크플로의 실행 조건에 포함
- `tls.sh`에서 `api.meochuri.xyz`와 `meochuri.xyz`를 포함하는 SAN 인증서 발급·갱신

원문을 변경하면 새 버전과 URL을 `documents.json`에 등록한다. 이미 게시한 날짜 URL의 내용을 바꾸지 않고 새 날짜 URL을 생성한다.
시행 예정 문서는 `current: false`로 등록해 날짜가 포함된 URL만 생성한다. 시행일 배포에서 이전
문서를 `current: false`로, 새 문서를 `current: true`로 바꿔 날짜 없는 대표 URL을 전환한다.

공고가 필요한 현재 문서에는 `noticePath`와 `noticeTitle`을 지정한다. 대표 페이지에만 공고
링크를 표시하며 날짜별 원문에는 추가하지 않는다. 12월 15일 처리방침 개정 공고는
`/legal/notices/privacy/2026-12-15`에서 제공하도록 준비했고, 대표 처리방침은 시행일 전환까지
10월 27일 원문을 유지한다. 실제 공고일과 시행일은 배포 전에 재확인한다.

## 개발자 웹사이트와 AdMob

소개 페이지 수정 후에도 위 생성·검증 명령을 실행하고 원본과 산출물을 함께 커밋한다.
이미지는 웹 게시용 JPEG와 앱 아이콘만 배포하며, 원본 PNG·사용하지 않는 이미지는 배포물에서 제외한다.
고객지원과 개인정보 처리방침·이용약관은 기존 URL을 유지한다.

운영 반영은 저장소의 `develop -> main` PR과 필수 검증 및 명시적인 병합 지시를 거친다.
배포 후 루트 페이지, 이미지, `/support`, `/legal/privacy`, `/legal/terms`의 HTTP 응답을 확인한다.
App Store Connect의 마케팅 URL에는 `https://meochuri.xyz/`를 사용한다.

`website-draft/app-ads.txt`는 2026-11-12 AdMob의 `app-ads.txt 설정 방법` 화면에서 확인한
현재 계정용 코드 스니펫이다. 게시자 ID는 공개 인증 파일에 필요한 값이며 비밀 인증키가 아니다.
원문을 수정하면 생성·검증 명령으로 배포물을 함께 갱신한다. 계정 변경 시 AdMob 화면에서
스니펫을 다시 확인하고, 기존 값을 추측해 대체하지 않는다.

배포 후 `https://meochuri.xyz/app-ads.txt`가 리디렉션 없이 HTTP 200과 일반 텍스트로
응답하며 원본 파일과 내용이 같은지 확인한다. App Store의 개발자 웹사이트가 반영되면
AdMob에서 업데이트 확인을 실행한다. 공개 파일 게시와 AdMob의 크롤링·인증 완료는 별개다.
