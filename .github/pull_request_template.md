<!--
PR 제목은 다음 형식을 사용합니다.
<type>(<scope>): <한국어 요약>

예: feat(food): 음식 이미지 추천 기능 추가
type과 scope의 상세 기준은 CONTRIBUTING.md를 참고합니다.
-->

## 변경 목적

<!-- 이 변경이 필요한 이유와 해결하려는 문제를 작성합니다. -->

## 주요 변경 사항

-
-

## 영향 범위

- [ ] Flutter 앱
- [ ] Backend
- [ ] Batch
- [ ] Common module
- [ ] 데이터베이스
- [ ] API 문서
- [ ] 개인정보 정책
- [ ] 배포·운영 설정
- [ ] 영향 없음

## 검증

<!-- 실행한 검증만 선택하고, 해당하지 않는 항목은 그대로 둡니다. -->

- [ ] `flutter analyze`
- [ ] `flutter test`
- [ ] `cd backend && ./gradlew test`
- [ ] `cd backend && ./gradlew javadoc`
- [ ] `cd batch && ./gradlew test`
- [ ] `cd batch && ./gradlew javadoc`
- [ ] `cd common-module && ./gradlew check`
- [ ] `cd common-module && ./gradlew javadoc`
- [ ] 수동 검증
- [ ] 검증 불필요

수동 검증 내용 또는 검증 불필요 사유:

<!-- 화면 확인, API 요청, 배치 실행 결과 또는 검증이 필요하지 않은 이유를 작성합니다. -->

## 데이터베이스 및 배포 고려사항

- [ ] DB 마이그레이션이 필요하지 않음
- [ ] DB 마이그레이션과 적용 순서를 문서화함
- [ ] 환경변수 추가·변경이 없음
- [ ] 환경변수와 배포 설정 변경을 문서화함
- [ ] 롤백 방법을 확인함
- [ ] 해당 없음

## UI 변경

<!-- UI 변경이 있으면 전후 스크린샷 또는 영상을 첨부하고, 없으면 "없음"으로 작성합니다. -->

## 관련 이슈 및 문서

- Closes #
- 관련 문서:

## 리뷰 포인트

<!-- 리뷰어가 집중해서 확인할 부분과 의도적인 트레이드오프를 작성합니다. -->

## 최종 확인

- [ ] PR 제목이 `<type>(<scope>): <한국어 요약>` 형식임
- [ ] 관련 테스트를 추가했거나 미추가 사유를 설명함
- [ ] API 변경 시 `docs/api/<module>/`과 모듈 README를 수정함
- [ ] 엔티티·인덱스 변경 시 운영 DB 마이그레이션을 검토함
- [ ] 개인정보 동작 변경 시 `docs/privacy/`를 검토함
- [ ] 민감한 `.env` 값이나 자격 증명을 포함하지 않음
