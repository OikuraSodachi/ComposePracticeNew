package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.todokanai.composepracticenew.compose.dialog.InfoDialog
import com.todokanai.composepracticenew.compose.dialog.CompressDialog
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

/**
 * dialogState 플래그와 ViewModel의 확인 대기 상태에 따라 파일 작업 다이얼로그를 조건부 렌더링한다.
 *
 * @param onSubmitSelection 확인한 작업의 대상으로 선택을 꺼내고 기본 모드로 되돌리는 콜백. 꺼낼 선택이 없으면 null
 * @param pendingRename 덮어쓰기 확인을 기다리는 이름 변경. null이면 확인 다이얼로그를 표시하지 않음
 */
@Composable
fun BottomButtonDialogHost(
    dialogState: BottomButtonDialogState,
    selectedList: List<FileHolderItem>,
    info: SelectionInfoActions,
    onSubmitSelection: () -> SubmittedSelection?,
    compress: CompressActions,
    rename: RenameActions<FileHolderItem, SubmittedItem>,
    pendingRename: PendingRename?,
    onDelete: (SubmittedSelection) -> Unit,
) {
    key(dialogState.openId) {
        dialogState.compressTarget?.let { folder ->
            // key(openId) 안에서 키 없이 remember — 연 회차마다 한 번만 제안한다. 입력란은 첫 구성의 값만 쓰므로, 리컴포지션마다 목록을 다시 훑을 필요가 없다
            val suggestedName = remember { compress.suggestName(selectedList) }
            CompressDialog(
                initialText = suggestedName,
                onConfirm = { name, password -> onSubmitSelection()?.let { compress.onCompress(it, folder, name, password) } },
                onDismiss = { dialogState.dismissCompress() },
                validate = { name -> compress.validateName(folder, name) }
            )
        }
    }
    SelectionEntryDialogs(
        openId = dialogState.openId,
        selectedList = selectedList,
        entryActions = dialogState.entryActions,
        onSubmitSelection = onSubmitSelection,
        rename = rename,
        pendingRename = pendingRename,
        onDelete = onDelete,
    )
    info.summary()?.let { summary ->
        InfoDialog(
            summary = summary,
            onDismiss = info.onDismiss
        )
    }
}
