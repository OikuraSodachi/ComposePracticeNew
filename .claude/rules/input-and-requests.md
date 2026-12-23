---
paths: "**/navigation/**, **/*ViewModel*.kt, **/*StateHolder*.kt, **/RemoteStorageEditor*.kt, **/*Frag.kt, **/PendingRequest*.kt, **/inputpolicy*/**, **/GuardedConfirmButton*.kt"
---

# 연타 막기와 일회성 요청

사용자 입력의 연타 막기(화면 이동, 다이얼로그 확인, 화면 안 비동기 처리, 차례로 묻는 창)와, ViewModel이 화면에 보내는 일회성 요청을 쓰거나 고칠 때 지킬 원칙이다.

- 연타(전역 `rules/repeated-input.md`)는 입력 처리 프리셋 모듈(`inputpolicy`·`inputpolicy-compose`, 고르기는 `inputpolicy/README.md`)로 막는다 — 쓰는 곳마다 따로 짜지 않는다(#535). 이 앱에서 쓰는 곳:
  - 사용자 입력으로 화면을 떠나는 `navigate`·`popBackStack`: 실행 직전에 그 destination의 `entry.isLifecycleResumed`(DropUnlessResumed). 저장소 화면만 예외로 클릭 시점에 버리고 이동 요청을 RESUMED까지 보관한다(`StorageFrag`, #542).
  - 화면을 떠나지 않는 비동기 처리: ViewModel의 `ExhaustLauncher`(#551). 새 입력이 앞 처리를 대신하는 곳: `LatestLauncher`, 새 처리 없이 멈출 때는 `cancel()`.
  - 다이얼로그 확인: `GuardedConfirmButton`(Once).
  - 차례로 묻는 창(업로드 충돌, 작업 질문함의 질문, 업로드 확인 중 창의 취소): 처리 명령에 창이 보인 대상의 id를 넘기고 그 id를 `rememberSettledInput`의 키로 쓴다(Settle).
- ViewModel이 화면에 요청하는 일회성 동작(화면 이동·닫기·앱 종료)은 이벤트가 아니라 `PendingRequest`로 보관하고, 화면은 `PendingRequestEffect`로 받는다(#534). 처리 시점에 버리는 요청도 처리한 것으로 알린다 — 보관했다가 나중에 실행하지 않도록.
