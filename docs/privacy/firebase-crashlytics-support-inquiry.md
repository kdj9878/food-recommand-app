# Firebase Crashlytics 지원 문의 기록

- 작성일: 2026-10-25 (Asia/Seoul)
- 수신처: [Firebase 공식 기술 지원](https://firebase.google.com/support/troubleshooter/contact)
- 분류: Troubleshooting / Crashlytics / Flutter / Client: iOS
- 지원 사례 번호: **10434129** (첨부된 Firebase 자동 접수 이메일 PDF에서 확인)
- 상태: **접수 확인·담당자 답변 대기** (2026-10-25). 자동 회신은 문의 수신 확인이며
  전송 큐 취소 가능 여부에 대한 기술 답변은 아님.
- 실제 전송 본문: 아래 Subject·Description을 그대로 사용했다고 사용자 확인 (2026-10-25).
- 이전 시도: 자동 제출 세 차례는 `요청을 제출하는 중에 오류가 발생했습니다.
  나중에 다시 시도해 주세요.` 오류로 실패.
- 계정 정보·사용자 보고서 원문·식별자·토큰은 본문과 첨부에서 제외

## Subject

Crashlytics iOS 12.15.0: cancel queued reports after consent withdrawal; manual upload migration

## Description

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
