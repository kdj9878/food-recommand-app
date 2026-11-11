# 메추리 개발자 웹사이트

`index.html`은 `https://meochuri.xyz/`에서 사용할 소개 페이지의 편집 원본이다.
기존 초안 미리보기 경로를 유지하기 위해 디렉터리 이름은 `website-draft/`로 유지한다.

- HTML은 이 디렉터리에서 수정
- `assets/`의 웹 게시용 JPEG와 앱 아이콘 사용
- 공개 페이지에는 로그인 필요 안내, 한국 App Store 링크와 기존 고객지원·정책 링크 포함
- 광고가 포함된 원본 화면은 보존하되 공개 페이지에서는 광고 제거 버전만 참조
- JavaScript, 쿠키, 분석 도구와 외부 폰트 없이 동작

루트에서 `python3 scripts/build_legal_site.py`를 실행하면 실제 참조 이미지와 HTML만
`legal-site/public/legal/developer/`로 복사된다. 원본과 생성 결과를 함께 반영한다.
생성과 배포 절차는 [정적 사이트 안내](../legal-site/README.md)를 따른다.
