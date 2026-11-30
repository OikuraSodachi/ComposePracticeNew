---
paths: "**/*Selection*.kt, **/SelectMode*.kt, **/FileTransferCoordinator*.kt, **/*Upload*.kt, **/ConflictGate*.kt"
---

# 선택 상태

CLAUDE.md의 UI Modes 절에서 나눈 규칙이다.

화면마다 선택 상태는 `SelectionState<Op, T>` 하나다(`FileTransferCoordinatorViewModel.localSelection` / `remoteSelection`, 전환은 `SelectionStateHolder`). 모드와 항목 목록을 한 값으로 묶어, 목록이 의미 있는 상태에만 둔다.

- `MultiSelect(selected)`, `Operation(operation, selected)` — 이 화면의 선택이 작업 대상(같은 저장소 작업, `SameStorageOperation`). 로컬의 작업은 `LocalOperation`(복사·이동·압축 해제)이며 로컬 목록의 지금 폴더에서 확인한다.
- `Receiving(transfer)` — 다른 화면에서 고른 것을 받는 전송 목적지(`TransferMode`: 로컬은 `LocalTransferMode`의 Download/ArchiveCopy, 원격은 Upload). 이 화면의 선택은 없고, 대기 대상은 전송이 직접 갖는다(다운로드·업로드는 `pending` 항목 목록, 압축 파일 항목 복사는 내용 보기에서 고른 `ArchiveEntrySelection`) — 전송마다 대상의 모양이 달라서다. 확인은 전송 종류에 대한 exhaustive `when`으로 나눈다(`confirmLocalTransfer`). 전송을 시작하면 받는 화면에 남아 있던 다중 선택·작업 목적지 확인·다른 전송 대기는 묻지 않고 버린다(의도된 동작 — 새 전송이 우선). 원격 세션이 끊길 때 버리는 전송 상태는 `.claude/rules/remote-connection.md`에 있다.
- `Default` — 선택도 대기 목록도 없다. 취소·뒤로가기·실행 후 모두 여기로 돌아가며 목록은 함께 사라진다.

선택 초기화 규칙(#226): 선택을 대상으로 하는 작업 함수(삭제·압축·복사·이동·압축 해제)는 목록 대신 `SubmittedSelection`만 받고, 이 값은 선택을 꺼내며 같은 갱신에서 기본 모드로 되돌리는 `SelectionStateHolder.submit()`(coordinator의 `submitLocalSelection` / `submitRemoteSelection`)만 만든다 — 선택을 비우지 않고 작업을 부르는 코드는 컴파일되지 않는다. 한 항목만 받는 작업(이름 변경)은 `SubmittedItem`만 받고, 이 값은 선택이 정확히 한 항목일 때만 꺼내는 `submitSingle()`(`submitLocalItem` / `submitRemoteItem`)만 만든다(#446) — 한 항목이라는 전제를 화면이 아니라 타입이 지킨다. 한 항목이 아니면 선택을 그대로 두고 null이다. `reset`은 취소·뒤로가기용이다. 비우는 시점은 작업 종류로 정한다:
- 같은 저장소 작업은 확인을 누를 때 비운다. 실행 중 충돌 질문에서 취소해도 선택은 돌아오지 않는다(작업은 확인으로 확정이다).
- 이름 변경은 이름 입력 창에서 확인할 때 비운다(창을 취소하면 선택 유지).
- 전송 진입(업로드·다운로드)은 보내는 화면의 선택을 꺼내 받는 화면의 대기 목록으로 넘긴다. 다운로드 대기 목록은 확인할 때 비운다(충돌은 실행 중에 묻는다). 업로드 대기 목록은 확인할 때 원격 화면에서 꺼내 그 확인이 들고 간다(`SelectionStateHolder.takeReceiving`) — 확인(폴더 안쪽 이름 읽기)하는 동안 다음 업로드가 원격 화면에 들어와도 앞의 업로드가 사라지지 않도록. 여러 업로드의 충돌 확인 창은 `ConflictGate`가 차례로 띄운다. 확인이 0.5초를 넘기면 진행 표시를 띄워(`UploadCheckingDialog`) 가장 먼저 시작한 확인을 멈출 수 있게 한다(`cancelUploadCheck` — 창이 가리킨 확인의 id로 멈추며, 이미 멈춘 확인이면 아무것도 하지 않는다). 확인을 취소·멈췄거나 목록을 확인하지 못했으면 원격 화면이 기본 모드일 때만 대기 목록을 돌려놓아 다시 확인할 수 있게 하고(`restoreReceiving`), 그사이 다른 선택·대기가 자리를 차지했으면 그 업로드는 끝난다.

다중 선택 편집: 길게 누른 뒤 끌기는 목록(`dragSelectGesture`)만 받는다 — 행이 길게 누르기를 감지하면 그 뒤 이벤트를 모두 소비해 목록의 드래그가 취소되므로 행(`FileHolder`)은 `clickable`만 쓴다. 목록은 드래그를 시작하면 손을 뗄 때까지 자식보다 먼저(Initial 패스) 이벤트를 소비해 입력을 독점한다 — 그러지 않으면 손을 뗄 때 행이 탭으로, 움직일 때 목록 스크롤이 드래그로 해석한다. 기본 모드에서 시작하면 다중 선택으로 들어가 범위를 선택하고, 다중 선택 중에 시작하면 시작 항목이 선택돼 있었는지로 범위를 해제하거나 선택한다(`DragSelection` — 범위 밖은 시작 때 상태를 유지). 시작 때의 선택은 항목이 아니라 경로로만 들고, 보고할 때마다 지금 목록에서 항목을 찾는다(#524) — 드래그 중 목록이 다시 조회돼 사라진 항목을 시작 때의 사본으로 선택에 되돌려 넣지 않도록. 범위의 두 끝점(시작한 항목, 손가락 아래 항목)은 위치가 아니라 목록 키(`fileListKeyOf`, 경로)로 정하고 범위는 매번 지금 목록에서 자른다(`dragRangeIn`) — 드래그 중 작업이 끝나 목록이 다시 조회되면 위치가 다른 항목을 가리키므로. 두 끝 사이에 끼어든 항목은 범위에 들어가고, 시작한 항목이 목록에서 사라지면 그 드래그의 범위 갱신을 멈춘다(선택은 남는다). 다중 선택 중 `SelectAllBar`는 지금 목록 전체 선택과 모두 해제를 오간다(모두 해제해도 다중 선택 모드는 유지). 모두 `replaceSelection`으로 반영한다. 드래그 선택(`dragSelectGesture`, `DragSelection`, `dragRangeIn`)과 `SelectAllBar`는 항목 타입과 목록 키 함수(`keyOf`)를 받아, 압축 파일 내용 보기(`ArchiveViewFrag`, 키 `archiveListKeyOf`)도 같은 부품을 쓴다 — 드래그를 시작할지와 범위를 더할지 뺄지는 화면이 `startSelection`으로 정한다. 두 목록의 행은 같은 틀(`SelectableFileRow`)로 선택을 표시한다. 압축 파일에 넣을 항목을 고르는 화면(`ArchiveAddPickerViewModel`, `archive.md`)도 같은 `SelectionStateHolder`(작업·전송 없음)와 파일 목록 부품을 쓰며, 목록 맞추기(`followListing`)·지금 폴더 안에서만의 다중 선택도 같다.

다중 선택으로 들어가도 목록의 위치·크기는 바뀌지 않는다(#520) — 길게 눌러 들어가는 순간 이어지는 드래그가 목록 기준 좌표로 손가락을 읽으므로, 목록이 움직이면 손가락을 끈 것처럼 처리된다. 그래서 `SelectAllBar`는 상단 버튼 바 자리를 같은 높이로 바꿔 쓰고(`OptionFrag`의 `selectionBar`), 하단 작업 버튼은 목록 위에 겹쳐 그리며 그 높이를 목록 안쪽 아래 여백으로만 받는다(`ListWithBottomButtons`). 모드에 따라 목록 둘레에 보이는 것을 더할 때도 목록 영역을 줄이거나 밀지 않는다. 그 대가로 다중 선택 중 드래그의 아래쪽 자동 스크롤 영역(목록 바닥에서 80dp)의 일부가 버튼 뒤에 놓인다 — 영역을 버튼 위로 옮기면 모드 전환 때 영역이 움직여 같은 증상이 생긴다.

다중 선택은 지금 폴더 안에서만 한다(#519) — 다른 폴더로 가면 선택이 보이지 않는 폴더의 항목을 담아, 하단 작업이 화면에 없는 항목까지 대상으로 하고 `SelectAllBar`의 선택 수와 체크 상태가 어긋난다. 그래서 다중 선택 중에는 폴더를 옮기는 입력이 이동하지 않는다: 행을 누르면 선택을 토글하고(`clickActionOf`), 뒤로가기는 선택을 비우고, 검색은 열지 않으며, 경로 표시줄은 눌러도 아무것도 하지 않는다(`allowsPathBarNavigation`, 경로 표시줄 모양은 그대로다). 다중 선택 중 폴더를 옮기는 입력을 새로 더할 때도 이 규칙을 따른다. 목적지를 찾는 작업·전송 모드는 이동한다.

다중 선택은 그 선택을 고른 목록에 묶인다(#524) — 같은 폴더를 다시 조회해 목록이 바뀌어도(다른 작업이 끝나 항목이 빠짐, 다른 앱이 지움) 화면에 없는 항목이 선택에 남지 않도록. coordinator가 두 화면의 목록 조회 상태를 지켜보다 다중 선택일 때만 맞춘다(`SelectionStateHolder.followListing`): 조회 결과(`Loaded`)가 오면 선택을 그 목록의 같은 경로 항목으로 바꾸고 목록에 없는 항목은 뺀다(`retainListed` — 모두 빠져도 모두 해제와 같이 다중 선택은 유지한다). 조회에 실패했거나 목록이 없으면(`Failed`/`NoPath`) 고를 항목이 없으므로 다중 선택을 끝낸다(`endMultiSelect`). 다시 조회하는 중(`Loading`)에는 결과를 기다리며 그대로 둔다. 작업 목적지 확인·전송 대기는 다른 폴더로 옮겨 다니는 상태라 맞추지 않는다.

UI는 `localMode()` / `remoteMode()`로 모드만 꺼내 분기하고(`derivedStateOf`로 모드 변경 시에만 리컴포지션), 행 강조는 `selected`만 본다. 원격 같은 저장소 작업(복사·이동)을 추가할 때는 원격의 `Op`(지금 `Nothing`)에 해당 타입을 넣는다.
