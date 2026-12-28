# 메추리 (Recommend Food App)

**오늘 뭐 먹지? 음식 사진으로 메뉴를 고르고, 좋아요한 음식 중 룰렛으로 한 끼를 결정하는 음식 추천 앱입니다.**

음식별 설명과 먹방 영상을 살펴보고, 마음에 드는 메뉴를 좋아요 목록에 모을 수 있습니다.

## 프로젝트 상태

App Store에 출시해 운영했던 서비스이며, 현재는 서비스 운영을 중지한 상태입니다.
개발 환경에서는 기능 개선과 유지보수를 지속할 예정입니다.

아래 기능과 앱 화면은 프로젝트의 구현 내용을 소개합니다.

## 구현한 주요 기능

- **음식 추천**: 음식 사진과 설명을 넘겨 보며 먹고 싶은 메뉴를 탐색합니다.
- **음식 상세·먹방 영상**: 음식 정보를 확인하고, 관련 먹방 영상을 최신순·추천순·조회수순으로 살펴봅니다.
- **좋아요한 음식**: 마음에 드는 메뉴를 저장하고 한곳에서 다시 확인합니다.
- **좋아요 음식 룰렛**: 저장한 메뉴 중 하나를 룰렛으로 골라 식사를 결정합니다.

## 앱 화면

| 음식 추천 | 음식 상세·먹방 영상 | 좋아요한 음식 | 좋아요 음식 룰렛 |
| :---: | :---: | :---: | :---: |
| <img src="legal-site/public/legal/developer/assets/app-recommendations-carousel.jpg" alt="김치찌개 사진과 설명이 표시된 음식 추천 화면" width="220"> | <img src="legal-site/public/legal/developer/assets/app-food-detail-no-ad.jpg" alt="마라탕 상세에서 먹방 영상을 최신순·추천순·조회수순으로 살펴보는 화면" width="220"> | <img src="legal-site/public/legal/developer/assets/app-favorites.jpg" alt="좋아요한 음식 목록과 룰렛 진입 메뉴" width="220"> | <img src="legal-site/public/legal/developer/assets/app-roulette.jpg" alt="좋아요한 음식으로 룰렛을 돌려 토마토 파스타가 선택된 화면" width="220"> |
| 사진과 설명으로 메뉴 탐색 | 음식별 정보와 먹방 영상 확인 | 마음에 드는 메뉴 모아 보기 | 저장한 메뉴 중 하나 선택 |

## 프로젝트·기술 문서

Flutter 앱, Spring Boot Backend, Spring Batch로 구성된 프로젝트입니다.

기술 문서·API 명세·운영 절차는 [Notion 메추리 - 문서](https://www.notion.so/41902e5184fb80eab990eed2a22edf31)에서 관리합니다.

- [카테고리별 문서 보기](https://www.notion.so/41902e5184fb80eab990eed2a22edf31?v=43102e5184fb8143b108000c012b503e)
- [프로젝트 개요·개발 환경](https://www.notion.so/43102e5184fb81969d87ddb14414fe86)
- [개발·커밋·병합 절차](https://www.notion.so/43102e5184fb81a4bd0fd481debbb9eb)
- [Backend](https://www.notion.so/43102e5184fb81409852cc9a3b08bee6) · [Batch](https://www.notion.so/43102e5184fb819ea3bcf5aa6b20d582)
- [Flutter 앱 설계](https://www.notion.so/43102e5184fb8191a6bbcd00d7a883ce)
- [API 명세](https://www.notion.so/43102e5184fb816294c3f1afaf8c7f93)
- [데이터베이스·인덱스](https://www.notion.so/43102e5184fb8125be96c492ec2c4b6c)
- [서버 배포·운영](https://www.notion.so/43102e5184fb81488390d49eadc7e4d3)
- [개인정보·동의 운영](https://www.notion.so/43102e5184fb815ebad1f5b806228bca)
- [음식 콘텐츠·시드](https://www.notion.so/43102e5184fb81b99b62d68101694d18)
- [스크립트 사용법](https://www.notion.so/43102e5184fb817a9232cae67fd05850)

작업 지침은 [AGENTS.md](AGENTS.md)를 따릅니다. 실제 서비스 게시에 필요한 약관·정책·고객지원 원본과 자동 생성 [음식 카탈로그](seed/FOOD_CATALOG.md)는 저장소에 유지합니다.
