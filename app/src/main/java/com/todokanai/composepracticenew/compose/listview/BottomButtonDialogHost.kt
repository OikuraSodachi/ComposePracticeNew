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
            val suggestedName = remember { compress.suggestBaseName(selectedList) }
            CompressDialog(
                initialBaseName = suggestedName,
                onConfirm = { baseName, password -> onSubmitSelection()?.let { compress.onCompress(it, folder, baseName, password) } },
                onDismiss = { dialogState.dismissCompress() },
                validate = { baseName -> compress.validateName(folder, baseName) }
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
