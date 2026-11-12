# 메추리 개발자 웹사이트

`index.html`은 `https://meochuri.xyz/`에서 사용할 소개 페이지의 편집 원본이다.
기존 초안 미리보기 경로를 유지하기 위해 디렉터리 이름은 `website-draft/`로 유지한다.

- HTML은 이 디렉터리에서 수정
- `assets/`의 웹 게시용 JPEG와 앱 아이콘 사용
- 공개 페이지에는 로그인 필요 안내, 한국 App Store 링크와 기존 고객지원·정책 링크 포함
- 광고가 포함된 원본 화면은 보존하되 공개 페이지에서는 광고 제거 버전만 참조
- `app-ads.txt`는 AdMob에서 직접 확인한 광고 판매자 코드의 게시 원본
- JavaScript, 쿠키, 분석 도구와 외부 폰트 없이 동작

## 앱 화면 이미지

- `assets/app-recommendations.png`: 중앙 카드를 넓히고 양옆 사진만 일부 표시하는 최신 메인 화면 원본
- `assets/app-recommendations-carousel.jpg`: 위 원본의 웹 게시용 이미지. 브라우저 캐시에 남은 이전 화면과 구분하기 위해 새 파일명 사용
- 추천 소개 문구와 이미지 대체 텍스트도 좌우 드래그·양옆 사진 선택·중앙 카드 상세 진입에 맞춰 관리
- 앱 화면을 교체할 때 원본 PNG, 게시용 JPEG, HTML의 이미지 경로·크기·대체 텍스트를 함께 확인
- 다른 기능 화면은 해당 기능의 UI가 바뀌었을 때 교체

루트에서 `python3 scripts/build_legal_site.py`를 실행하면 실제 참조 이미지와 HTML, `app-ads.txt`가
`legal-site/public/legal/developer/`로 복사된다. 원본과 생성 결과를 함께 반영한다.
생성과 배포 절차는 [정적 사이트 안내](../legal-site/README.md)를 따른다.
