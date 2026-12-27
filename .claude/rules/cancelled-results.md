---
paths: "**/Local*.kt, **/*Archive*.kt, **/ftp/**, **/*Ftp*.kt, **/*Operation*.kt, **/*Progress*.kt, **/FinishingOnIo.kt, **/FinishedResult.kt, **/FailureCollection.kt"
---

# 취소와 작업 결과

파일·서버를 바꾸는 작업이 취소와 겹쳤을 때 무엇을 알릴지를 정하는 코드를 쓰거나 고칠 때 지킬 원칙이다. 할 일을 끝까지 시도했으면 그 결과를, 도중에 멈췄으면 취소를 알린다(#729). 멈춘 작업이 남긴 파일은 루트 `README.md` "지원 범위"를 따른다.

- 여러 항목 작업은 다음 항목을 시작하기 전에 취소를 확인하고(`ensureActive`), 항목을 마친 뒤의 보고는 취소를 확인하지 않는 `ProgressListener.afterItem`으로 한다. Why: 마지막 항목 뒤에 확인하면 끝난 작업의 결과가 버려진다.
- 파일·서버를 바꾸고 결과를 돌려주는 경계는 `finishingOnIo`(스레드 전환)나 `keepingFinished`(`coroutineScope` 등)로 감싼다. Why: `withContext`·`coroutineScope`는 블록이 값을 낸 뒤의 취소로 그 값을 버린다.
- 도중에 멈춘 실패(`ItemFailed`·`ConnectionLost`)를 작업 전체의 결과로 낼 수 있는, 진행 표시가 있는 작업은 로컬이면 `localOperation`, 원격이면 `withOperationSession`으로 실행한다. Why: 위 경계만 쓰면 취소한 뒤 연결이 끊기거나 입출력이 실패해 멈춘 작업이 취소가 아니라 실패로 알려진다.
