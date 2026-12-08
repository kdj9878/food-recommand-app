# 개인정보 및 동의 정책 문서

서비스에서 회원 이력과 개인정보를 처리하는 기준 문서를 관리한다.

2026-10-27 개정의 적용 대상은 [이용약관](versions/service-terms-2026-10-27.md),
[개인정보 처리방침](versions/privacy-policy-2026-10-27.md),
[오류·진단 동의서](versions/crash-diagnostics-consent-2026-10-27.md)다.
11월 21일 날짜 원문은 게시 이력으로 보존한다. 결정 이력이 없는 예정본의 DB 등록 정보는
데이터 보정 전용 V9로 변경하며 실제 운영 적용 여부는 별도 확인 대상이다.
아래 기존 원문과 예정본은 보존 자료이고, 대표 URL은 새 10월 버전을 가리키도록 생성한다.
실제 운영 전환은 정적 사이트 배포와 DB 등록 정보 일치 확인 후 완료로 판단한다.

접속·접근 감사와 AWS 위탁을 반영한 [12월 15일 시행 예정본](versions/privacy-policy-2026-12-15.md)을
`current:false`로 준비했다. 공고일 12월 8일·시행일 12월 15일은 게시 준비 일정이며 실제 공고
게시가 늦어지면 원문과 버전·UTC 시행 시각을 함께 재검토한다.
[개정 공고](notices/privacy-policy-2026-12-15.md)와 현재 대표 페이지의 공고 링크, V23의 미래 문서
등록도 준비했다. 시행 시각은 `2026-12-14 15:00:00 UTC`이며 기존 회원 차단형 재동의는 추가하지
않는다. 운영 배포와 대표 URL 전환은 아직 수행하지 않았다. 공고 게시·새 DB 문서 등록·시행일
전환까지 확인한 뒤 적용 완료로 판단한다.

확정 원문의 공개용 정적 HTML, 원문 해시와 버전 URL은 [`legal-site/README.md`](../../legal-site/README.md)의 생성 절차로 관리한다. 실제 호스팅 연결 전에도 `python3 scripts/build_legal_site.py --check`로 커밋된 게시 산출물과 원문의 일치를 검증한다.

| 문서 | 설명 |
| --- | --- |
| [개인정보 처리 및 동의 정책](consent-policy.md) | 서비스 전체의 필수·선택 고지, 동의 시점, 버전과 철회 원칙 |
| [개인정보 데이터 인벤토리](data-inventory.md) | 앱·서버·외부 SDK가 처리하는 데이터와 보존·삭제 현황 |
| [이력 활용 동의와 추천 운영 정책](history-usage-consent-policy.md) | 동의 항목, 정책 버전, 추천 분기, 이벤트 수집, 철회 삭제와 운영 점검 기준 |
| [Google 프로필 정보 활용 정책](google-profile-consent-policy.md) | 성별·출생연도 추가 권한, People API 조회와 철회 삭제 기준 |
| [검색·행동 이력 활용 동의](consents/history-usage.md) | 개인화 추천용 검색·선택 이력 수집과 철회에 관한 대외 게시 최종 원문 |
| [Google 프로필 정보 활용 동의](consents/google-profile.md) | People API 성별·출생연도 선택 수집과 국외 처리에 관한 대외 게시 최종 원문 |
| [맞춤형 광고 활용 동의](consents/personalized-ads.md) | Google Mobile Ads 맞춤형 광고와 국외 처리에 관한 대외 게시 최종 원문 |
| [오류·진단 데이터 처리 동의](consents/crash-diagnostics.md) | Firebase Crashlytics 처리위탁·국외 이전에 관한 대외 게시 최종 원문 |
| [수동 전송·취소 한계 반영 오류·진단 동의](versions/crash-diagnostics-consent-2026-10-27.md) | 2026년 10월 27일 개정 원문. 운영 반영은 배포 확인 필요 |
| [서비스 이용약관 이전 원문](service-terms.md) | 2026년 9월 1일 버전 보존 |
| [Apple 로그인 반영 서비스 이용약관](versions/service-terms-2026-10-27.md) | 2026년 10월 27일 개정 원문 |
| [만 14세 미만 가입 문의 응대 절차](underage-account-inquiry-response.md) | 가입 문의 접수, 회원 탈퇴 안내, 장애 지원과 문의 정보 삭제 기준 |
| [개인정보 침해사고 대응 절차](privacy-incident-response.md) | 개인정보 유출·침해 의심 사고의 차단, 조사, 72시간 통지·신고와 복구 기준 |
| [개인정보 접근 감사 운영 절차](access-audit-operation.md) | 접속 기록·운영자 조회 감사 보관, 개인별 DB 계정 전환과 운영 적용 검증 |
| [개인정보 권리 요청 처리 절차](data-subject-rights-request.md) | 열람·정정·삭제·처리정지·동의 철회와 회원 탈퇴 요청의 접수·확인·통지 기준 |
| [개인정보 처리방침 이전 원문](privacy-policy.md) | 2026년 9월 1일 버전 보존 |
| [Apple 로그인 반영 개인정보 처리방침](versions/privacy-policy-2026-10-27.md) | 2026년 10월 27일 개정 원문 |
| [스토어 데이터 신고 점검표](store-data-disclosure.md) | App Store App Privacy와 Google Play Data Safety 신고 후보 및 검증 절차 |
| [Google 광고 SDK 추적 신고 지원 답변](https://app.notion.com/p/41902e5184fb8142b1e8d48f3b754088) | 현재 ATT 미승인 구성의 Device ID 추적 No 근거, 정적 매니페스트 보존과 심사 Notes 문구 |
| [외부 사업자 개인정보 처리 및 국외 이전 확정 체크리스트](external-provider-overseas-transfer-checklist.md) | Google 연동 서비스의 데이터 흐름, 법적 분류와 국외 이전 세부사항 확정 절차 |

API 요청·응답 형식은 [`../api/`](../api/README.md), 앱 화면 동작은
[`../app/`](../app/README.md), 데이터 보존 기간은
[검색 이력 이벤트 및 보존 정책](../mvp/food-search-history/event-retention-policy.md)을
함께 참고한다.

대외 게시의 현재 버전은 `legal-site/documents.json`에서 `current:false`가 아닌 원문을 사용한다.
날짜 버전 URL은 계속 보존하고 대표 URL은 시행하는 버전으로 전환한다.
스토어 신고는 `store-data-disclosure.md`를 그대로 복사하지 않고 제출할 빌드,
SDK 버전과 콘솔 설정을 다시 확인한다. 게시 전에는 최종 원문과 실제 운영 설정이 일치하는지 다시
검토한다.
