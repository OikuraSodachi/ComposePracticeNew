package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import com.todokanai.composepracticenew.compose.dialog.DeleteDialog
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

/**
 * 로컬·원격 목록 하단 버튼이 함께 쓰는 선택 항목 다이얼로그(이름 변경·덮어쓰기 확인·삭제)를 열림 상태에 따라 렌더링한다.
 * 열림 상태는 화면마다 다른 다이얼로그 상태 클래스가 보유하고, 이 컴포저블은 그 값과 콜백만 받는다.
 *
 * @param openId 다이얼로그를 연 회차의 id. 이름 변경 입력 상태를 회차마다 분리하는 키로 쓴다
 * @param selectedList 현재 선택된 파일 목록
 * @param entryActions 이름 변경·삭제 다이얼로그 열림 상태
 * @param onSubmitSelection 확인한 삭제의 대상으로 선택을 꺼내고 기본 모드로 되돌리는 콜백. 꺼낼 선택이 없으면 null
 * @param rename 이름 변경 다이얼로그의 콜백 묶음
 * @param pendingRename 덮어쓰기 확인을 기다리는 이름 변경. null이면 확인 다이얼로그를 표시하지 않음
 * @param onDelete 선택에서 꺼낸 항목의 삭제 실행 콜백
 */
@Composable
fun SelectionEntryDialogs(
    openId: Long,
    selectedList: List<FileHolderItem>,
    entryActions: EntryActionDialogs,
    onSubmitSelection: () -> SubmittedSelection?,
    rename: RenameActions<FileHolderItem, SubmittedItem>,
    pendingRename: PendingRename?,
    onDelete: (SubmittedSelection) -> Unit,
) {
    SelectionRenameDialogs(
        openId = openId,
        selectedList = selectedList,
        isOpen = entryActions.renameDialog,
        onDismiss = entryActions::dismissRename,
        nameOf = { it.name },
        isDirectoryOf = { it.isDirectory },
        rename = rename,
        pendingRename = pendingRename,
    )
    if (entryActions.deleteDialog) {
        DeleteDialog(
            onConfirm = { onSubmitSelection()?.let(onDelete) },
            onDismiss = entryActions::dismissDelete
        )
    }
}
