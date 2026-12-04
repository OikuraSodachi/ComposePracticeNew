---
paths: "**/*Conflict*.kt, **/*Question*.kt, **/*Upload*.kt, **/*Rename*.kt, **/*NameMatching*.kt, **/LocalTreeTransfer.kt, **/LocalArchiveExtraction.kt, **/FileOperationOrchestrator.kt, **/*Download*.kt"
---

# 이름 충돌 판정

작업 대상의 이름 충돌을 판정하고 사용자에게 묻는 코드를 쓰거나 고칠 때 지킬 원칙이다.

- 로컬에 쓰는 작업의 충돌은 쓰는 시점의 파일 시스템 결과로 판정하고, 저장소 계약이 받은 `WriteConflictResolver`로 묻는다(조합별 처리는 `WriteConflictKind`·`ConflictChoice`, 묻는 범위는 `WriteConflictResolver`, 폴더를 묻지 않고 합치는 작업은 그 저장소 함수의 KDoc). 로컬 쓰기는 `LocalConflictWrites.kt`의 도우미로만 자리를 확보한다.
- 묻기는 `FileOperationOrchestrator.launchAsking`이 작업 질문함(`OperationQuestions`)에 맡긴다. 새 질문 종류도 같은 질문함으로 묻는다 — 두 다이얼로그가 동시에 뜨지 않도록.
- 목록으로 판정하는 것은 업로드와 이름 변경뿐이며 `ConflictCheckUseCase`만 한다. ViewModel은 UI 상태로 충돌을 판정하지 않는다.
- 목록으로 판정할 때 두 이름이 같은 항목인지는 `StorageNameMatching`의 비교 값으로만 비교한다. 예외: 압축 파일 안의 항목 이름은 `ArchiveEditRepository` 계약대로 비교한다. Why: 압축 파일을 고치는 쪽과 판정이 다르면 덮어쓰기를 확인받고도 두 항목이 함께 남는다.
