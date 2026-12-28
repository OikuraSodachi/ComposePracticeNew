---
paths: "**/*Selection*.kt, **/*SelectMode*.kt, **/FileTransferCoordinator*.kt, **/*Upload*.kt, **/ConflictGate*.kt, **/ListWithBottomButtons*.kt, **/DragSelect*.kt, **/SelectAllBar*.kt, **/SelectableFileRow*.kt, **/ArchiveAddPicker*.kt"
---

# 선택 상태

목록의 선택 상태와 선택한 항목을 대상으로 하는 작업을 쓰거나 고칠 때 지킬 원칙이다.

- 파일 목록 화면마다 선택 상태는 `SelectionState<Op, T>` 하나이며 `SelectionStateHolder`의 전환 함수로만 바꾼다. 선택을 대상으로 하는 작업 함수는 목록 대신 `SubmittedSelection`·`SubmittedItem`을 받는다 — 선택을 비우지 않고 작업을 부르는 코드가 컴파일되지 않도록. 새 작업 함수도 이 타입을 받는다.
- 압축 파일 내용 보기의 선택은 `SelectionState`가 아니라 `ArchiveSelection` 하나이며 `ArchiveSelectionStateHolder`의 전환 함수로만 바꾼다(#677). Why: 선택을 경로가 아니라 항목 키로 들어 `SelectionStateHolder`에 합칠 수 없고, 전환이 여러 클래스에 나뉘면 규칙을 고칠 때 한쪽을 빠뜨린다.
- 원격 같은 저장소 작업(복사·이동)을 추가할 때는 원격의 `Op`(지금 `Nothing`)에 해당 타입을 넣는다.
- UI는 `localMode()` / `remoteMode()` / `pickerMode()`로 모드만 꺼내 분기하고, 행 강조는 `selected`만 본다.
- 다중 선택은 지금 폴더 안에서만 한다(#519). 다중 선택 중 폴더를 옮기는 입력을 새로 더할 때도 이동하지 않게 한다(`clickActionOf`·`allowsPathBarNavigation`).
- 다중 선택으로 들어가도 목록의 위치·크기는 바뀌지 않는다(#520). 모드에 따라 목록 둘레에 보이는 것을 더할 때는 목록 영역을 줄이거나 밀지 않고 겹쳐 그린다(`ListWithBottomButtons`).
- 드래그 선택과 모두 선택은 같은 부품(`dragSelectGesture`·`DragSelection`·`SelectAllBar`, 행 틀 `SelectableFileRow`)을 쓴다. 새 목록도 항목 타입과 목록 키 함수를 넘겨 이 부품을 쓴다.
