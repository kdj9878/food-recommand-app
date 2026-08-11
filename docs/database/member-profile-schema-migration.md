# 회원 프로필 스키마 마이그레이션

## SSO 원본 표시 이름 제거

회원 화면에는 `member_profiles.name`만 사용하며 Google 원본 표시 이름을 별도 보관하지 않는다.
애플리케이션 배포 전에 운영 DB에서 다음 변경을 적용한다.

```sql
ALTER TABLE member_profiles
    DROP COLUMN sso_display_name;
```

## 배포 순서

1. 운영 DB 백업과 `member_profiles.sso_display_name` 의존 쿼리 부재 확인
2. 위 DDL 적용
3. Backend 배포
4. `ddl-auto=validate` 설정으로 Backend 기동 확인
5. 기존 회원 로그인, 신규 가입과 탈퇴 후 재가입 smoke test

롤백 시에는 애플리케이션 롤백 전에 nullable 컬럼을 복구한다.

```sql
ALTER TABLE member_profiles
    ADD COLUMN sso_display_name VARCHAR(100) NULL;
```
