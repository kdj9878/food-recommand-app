# 운영 DB 접속 가이드

로컬 macOS에서 Session Manager 포트 포워딩을 열고 DBeaver로 운영 MySQL에
접속하는 절차를 설명한다. AWS 계정, IAM Identity Center 사용자, Permission Set과
CLI 프로파일을 생성하는 방법은 다루지 않는다.

개인정보 조회는 [개인정보 접근 감사 운영 절차](../privacy/access-audit-operation.md)에 따라
개인별 EXECUTE 전용 계정과 `scripts/privacy_support.py`로 전환한다. V21·역할·계정 전환을
완료하기 전에는 감사 대응 완료가 아니다. 아래 터널 절차는 유지하며, DBeaver의 개인정보
테이블 임의 조회 권한은 전환 시 제거한다. 공유 서비스 계정이나 root를 지원 업무에 사용하지 않는다.

## 1. 사전 조건

접속 전에 다음 항목이 준비되어 있어야 한다.

- AWS CLI v2
- Session Manager Plugin
- 운영 EC2에 포트 포워딩할 수 있는 AWS CLI 프로파일
- 운영 MySQL 사용자 이름과 비밀번호
- DBeaver와 MySQL 드라이버

설치와 로그인 상태를 확인한다.

```bash
aws --version
session-manager-plugin --version
aws sts get-caller-identity --profile <AWS_SSO_PROFILE>
```

마지막 명령에서 운영 EC2가 속한 AWS 계정과 허용된 Role이 표시되어야 한다.

## 2. SSO 로그인

CLI 세션이 없거나 만료되었으면 로그인한다.

```bash
aws sso login --profile <AWS_SSO_PROFILE>
```

`<AWS_SSO_PROFILE>`에는 로컬에 설정된 운영 DB 접속용 프로파일 이름을 입력한다.

## 3. 포트 포워딩 시작

다음 명령으로 로컬 `13306` 포트를 운영 EC2의 `3306` 포트에 연결한다.

```bash
aws ssm start-session \
  --target i-01c1dbc7056031002 \
  --region ap-northeast-2 \
  --profile <AWS_SSO_PROFILE> \
  --document-name AWS-StartPortForwardingSession \
  --parameters '{"portNumber":["3306"],"localPortNumber":["13306"]}'
```

다음과 유사한 메시지가 출력되면 포트 포워딩이 열린 상태다.

```text
Port 13306 opened for sessionId ...
Waiting for connections...
```

이 터미널은 DBeaver를 사용하는 동안 열어 둔다. `Ctrl+C`를 누르거나 터미널을
닫으면 DB 연결도 종료된다.

## 4. DBeaver 연결 설정

DBeaver에서 `New Database Connection`을 선택하고 MySQL 연결을 만든다.

| 항목 | 값 |
| --- | --- |
| Host | `127.0.0.1` |
| Port | `13306` |
| Database | `food-recommend-service` |
| Username | 발급받은 운영 MySQL 사용자 |
| Password | 발급받은 운영 MySQL 비밀번호 |

필요하면 다음 JDBC URL을 사용한다.

```text
jdbc:mysql://127.0.0.1:13306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
```

DBeaver의 SSH 설정은 사용하지 않는다. Session Manager가 별도 터미널에서 이미
터널을 제공하므로 DBeaver는 로컬 `127.0.0.1:13306`에 직접 연결한다.

`Test Connection`이 성공하면 연결 설정을 저장한다.

## 5. 운영 DB 사용 수칙

- 가능하면 읽기 전용 MySQL 계정을 사용한다.
- DBeaver의 자동 커밋을 끄고 변경 쿼리는 실행 전 대상과 조건을 다시 확인한다.
- `UPDATE`와 `DELETE`에는 대상 범위를 제한하는 `WHERE`가 있는지 확인한다.
- 운영 DB 비밀번호를 저장소, 문서, 명령행 인자나 화면 공유에 노출하지 않는다.
- 로컬 애플리케이션을 운영 DB에 직접 연결하지 않는다. 애플리케이션 기동 과정에서
  Flyway migration이나 쓰기 작업이 실행될 수 있다.
- 작업을 마치면 DBeaver 연결을 끊고 포트 포워딩 터미널을 종료한다.

## 6. 문제 해결

### 프로파일을 찾을 수 없음

```text
The config profile (...) could not be found
```

설정된 프로파일 이름을 확인한다.

```bash
aws configure list-profiles
```

목록에 표시된 정확한 이름을 `--profile`에 사용한다.

### SSO 세션 만료

SSO 관련 인증 오류가 발생하면 다시 로그인한 뒤 포트 포워딩을 시작한다.

```bash
aws sso login --profile <AWS_SSO_PROFILE>
```

### Session Manager Plugin을 찾을 수 없음

```text
SessionManagerPlugin is not found
```

`session-manager-plugin --version`으로 설치와 PATH 설정을 확인한다.

### 로컬 포트가 이미 사용 중임

`13306`을 다른 프로세스가 사용 중이면 사용하지 않는 로컬 포트로 변경한다.

```bash
aws ssm start-session \
  --target i-01c1dbc7056031002 \
  --region ap-northeast-2 \
  --profile <AWS_SSO_PROFILE> \
  --document-name AWS-StartPortForwardingSession \
  --parameters '{"portNumber":["3306"],"localPortNumber":["13307"]}'
```

DBeaver의 Port도 동일하게 `13307`로 변경한다.

### DBeaver에서 Connection refused 발생

- 포트 포워딩 터미널이 계속 실행 중인지 확인한다.
- DBeaver Host가 `localhost`가 아닌 `127.0.0.1`인지 확인한다.
- DBeaver Port가 포워딩 명령의 `localPortNumber`와 같은지 확인한다.

### MySQL Access denied 발생

터널은 정상적으로 열렸지만 MySQL 인증에 실패한 상태다. 운영 MySQL 사용자 이름,
비밀번호와 해당 데이터베이스 접근 권한을 확인한다.
