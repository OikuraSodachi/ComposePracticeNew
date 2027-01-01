package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.todokanai.composepracticenew.compose.dialog.InfoDialog
import com.todokanai.composepracticenew.compose.dialog.CompressDialog
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogState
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
