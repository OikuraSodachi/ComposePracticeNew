---
paths: "**/*Progress*.kt, **/*Phase*.kt, **/*Notice*.kt, **/*Notification*.kt, **/*Orchestrator*.kt, **/*Operation*.kt, **/*UseCase*.kt, **/*Repository*.kt, **/FailureText.kt, **/MainActivity.kt, **/MyApplication.kt, **/LeftoverDiscarder*.kt, **/ftp/**, **/PathNavigator*.kt, **/InvalidNameRejection*.kt, **/RemainingTime*.kt, **/LocalEntryMutator*.kt, **/LocalArchiveExtraction*.kt, **/ZipArchiveAppend*.kt"
---

# 작업 진행·알림

진행 표시가 있는 작업과 작업 결과 알림을 쓰거나 고칠 때 지킬 계약과 의존 방향이다.

- 진행 표시가 있는 작업의 저장소 계약은 그 작업의 대상 전체를 한 번에 받는다 — 진행(`ProgressPhase`)은 구현이 계산한 퍼센트·전체 수라 부르는 쪽이 대상별 보고를 합칠 수 없다. 대상 하나를 받는 계약을 UseCase가 반복해 부르면 진행이 대상마다 0%로 돌아간다(#355). 기존 계약에 진행 표시를 붙일 때도 받는 범위를 함께 바꾼다.
- 진행 상태는 쓰는 쪽 `ProgressReporter`(작업 인스턴스 ID를 발급하는 `FileOperationOrchestrator`와 그것이 작업마다 만드는 `OperationProgress`만), 읽는 쪽 `ProgressRepository`로만 의존한다. 알릴 메시지는 넣는 쪽 `OperationNoticeReporter`, 꺼내는 쪽 `OperationNoticeRepository`로만 의존한다. 실행 전 거부와 취소 뒤 정리하지 못한 것(`NoticeMessage.Leftover`)은 오케스트레이터를 거치지 않고 직접 넣는다.
- 메시지는 문장이 아니라 domain sealed `NoticeMessage`로 넣고, 표시 문구는 app의 `noticeTextOf`가 exhaustive `when`으로 정한다. 저장소와 UseCase는 실패 원인에 작업 맥락을 붙이지 않는다(머리말은 `OperationKind`로 app이 정한다).
- 진행 단계를 받는 쪽은 `ProgressPhase`·`IndeterminatePhase`에 대한 exhaustive `when`으로 가른다. 퍼센트를 낼 수 없는 단계도 일하는 동안 보고한다 — 진행 보고가 취소를 확인하는 자리다. 아직 셀 것이 없어도 `ProgressPhase.Starting`으로 보고해도 된다.
