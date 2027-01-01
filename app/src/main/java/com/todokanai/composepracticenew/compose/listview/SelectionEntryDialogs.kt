package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import com.todokanai.composepracticenew.compose.dialog.DeleteDialog
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.viewmodel.EntryActionDialogs
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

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
