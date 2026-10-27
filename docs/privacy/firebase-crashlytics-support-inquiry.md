# Firebase Crashlytics 지원 문의 기록

- 작성일: 2026-10-25 (Asia/Seoul)
- 수신처: [Firebase 공식 기술 지원](https://firebase.google.com/support/troubleshooter/contact)
- 분류: Troubleshooting / Crashlytics / Flutter / Client: iOS
- 지원 사례 번호: **10434129** (첨부된 Firebase 자동 접수 이메일 PDF에서 확인)
- 상태: **담당자 기술 답변 확인** (2026-10-26 대화에서 사용자 제공 회신 확인).
  GoogleDataTransport 인계 이후 취소 불가, 기존 설치의 첫 전환 실행 예외 및 수동 전송 권장 흐름 확인.
- 실제 전송 본문: 아래 Subject·Description을 그대로 사용했다고 사용자 확인 (2026-10-25).
- 이전 시도: 자동 제출 세 차례는 `요청을 제출하는 중에 오류가 발생했습니다.
  나중에 다시 시도해 주세요.` 오류로 실패.
- 계정 정보·사용자 보고서 원문·식별자·토큰은 본문과 첨부에서 제외

## 기술 답변 요약과 적용 범위

아래는 사용자가 제공한 Firebase Support 담당자 회신의 요약이다. 원문에 사례 번호와
발송 날짜는 다시 기재되지 않았으며 기존 문의의 다섯 질문에 대한 답변으로 사용자 확인에 따라
이 사례에 연결한다. 확인일은 회신의 발송일을 추정한 값이 아닌 대화에서 확인한 날짜다.

| 질문 | 지원 답변 |
| --- | --- |
| 기존 GoogleDataTransport 큐 취소 | 공개 취소 API 없음. `deleteUnsentReports()`는 자동 수집이 비활성화된 상태에서 Crashlytics 자체 저장소에 남은 보고서만 삭제하며 GDT 큐에는 영향 없음 |
| 명시적 전송 이후 철회 | GDT에 인계된 보고서의 진행 중 업로드·재시도를 중지하지 못함. Flutter Future 완료는 iOS SDK 로컬 호출 완료이며 서버 수신 완료가 아님 |
| 수집 비활성화 적용 시점 | 설정은 실행 간 유지되고 자동 수집 비활성화는 다음 실행에 적용. getter가 즉시 false여도 이미 인계된 보고서는 전송 가능 |
| 기존 자동 수집 true 설치의 전환 | 저장된 SDK override가 Info.plist와 Firebase 기본 설정보다 우선. Firebase 초기화 전에 이를 지우는 공개 API가 없어 첫 전환 실행은 이전 보고서를 자동 전송할 수 있음. false 저장 이후 후속 실행은 비활성화로 시작 |
| 권장 수동 흐름 | Info.plist false 유지, 시작 시 SDK false 저장, 동의 시 true 재활성화 금지. 실행당 한 번 보고서를 확인하고 Backend 동의 확정 후 send/delete 결정. 해당 실행에서 결정하지 않으면 보고서는 디스크에 남음 |

전송 취소의 경계는 **GoogleDataTransport 인계 시점**이다. 현재 구현의 자동 수집 상시
비활성화와 동의 복원 후 명시적 전송 방향은 지원팀의 권장 흐름과 부합한다. 앱의 추가적인
이전 실행 적격성 마커·실패 후 보수적 폐기 규칙까지 지원팀이 개별 검토·승인한 것으로
해석하지 않는다. SDK에 남은 보고서는 결정하지 않으면 보존되지만, 앱은 동의 조회 실패
실행을 거쳤을 때 다음 실행에서 해당 보고서를 보수적으로 폐기할 수 있다.

지원팀은 직전 실행 충돌 확인 API도 선택적으로 언급했으나, 이것이 GDT 전송 취소나
서버 수신 보장·완전한 중복 제거 기능이라는 의미는 아니다. 이번 답변만으로 추가하지 않는다.

후속 조치:

- 기존 큐 취소 항목은 답변 대기에서 **SDK 공개 API로 취소 불가가 확인된 제약**으로 변경.
- 철회 보장 범위는 새 전송 결정 차단과 Crashlytics 보관 보고서 폐기이며 이미 인계된 보고서의
  중지까지 약속하지 않도록 문서·동의 안내의 표현 검토. 게시된 정책 원문은 이번 기록에서 변경하지 않음.
- 기존 설치 전환은 첫 실행의 예외와 후속 실행 비활성화를 구분해 실기기 검증·기록.
- 비공개 SDK 설정·캐시 파일 삭제는 도입하지 않으며 수동 모드 정상·철회 검증 결과와 구분.

## 전송한 Subject

Crashlytics iOS 12.15.0: cancel queued reports after consent withdrawal; manual upload migration

## 전송한 Description

Please clarify cancellation of pending Crashlytics uploads after consent withdrawal.

SDKs: Flutter firebase_crashlytics 5.2.6 / firebase_core 4.12.1; iOS FirebaseCrashlytics
12.15.0 / GoogleDataTransport 10.1.0. iPhone 15, iOS 27.2.0, no debugger.

Info.plist FirebaseCrashlyticsCollectionEnabled=false. Previously we enabled automatic
collection after backend diagnostics consent. Withdrawal calls
setCrashlyticsCollectionEnabled(false), then deleteUnsentReports().

Repro (2026-10-25 Asia/Seoul): consent enabled; block crashlyticsreports-pa.googleapis.com
with Charles; go offline and force crash; restore Wi-Fi/relaunch with upload blocked;
withdraw consent and confirm backend save; leave consent off; unblock/relaunch.
Connection blocked at 17:07:12, then uploaded at 17:07:51; same earlier crash received in Firebase.

Source suggests reports are handed to GoogleDataTransport before the original report is
removed. We are changing to always disable automatic collection, await backend consent
restoration, then explicitly send/delete eligible previous-run reports once per launch.
We will not manipulate private storage.

Questions:

1. Is there a supported public API to cancel reports already queued in GoogleDataTransport
   but not delivered? Does deleteUnsentReports affect that queue?
2. After sendUnsentReports(), can later withdrawal stop retry/in-flight uploads?
   What does Flutter Future completion guarantee?
3. What takes effect immediately versus next launch when disabling collection?
4. How can existing installs with persisted automatic collection=true migrate before SDK
   startup, without private keys/files? Can the transition launch still upload old reports?
5. If immediate cancellation is unsupported, please confirm the cancellation boundary and
   supported manual-upload lifecycle (including once-per-launch check/send/delete and
   late consent restoration).
