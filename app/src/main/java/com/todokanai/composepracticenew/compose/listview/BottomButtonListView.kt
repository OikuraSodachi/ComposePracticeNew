package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

@Composable
fun BottomButtonListView(
    modifier: Modifier,
    selectMode: LocalSelectMode,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
    onResetSelection: () -> Unit,
    onSubmitSelection: () -> SubmittedSelection?,
    selectedList: () -> List<FileHolderItem>,
    info: SelectionInfoActions,
    transfer: LocalTransferActions,
    onRequestConfirm: (SubmittedSelection, SelectMode.LocalOperation) -> Unit,
    compress: CompressActions,
    canUnzip: (List<FileHolderItem>) -> Boolean,
    rename: RenameActions<FileHolderItem, SubmittedItem>,
    pendingRename: PendingRename?,
    onDelete: (SubmittedSelection) -> Unit,
) {
    val dialogState = rememberBottomButtonDialogState()
    val currentSelectedList = selectedList()

    val latestSelectedList by rememberUpdatedState(currentSelectedList)

    val onConfirmOperation: (SelectMode.LocalOperation) -> Unit = remember(onRequestConfirm, onSubmitSelection) {
        { mode -> onSubmitSelection()?.let { onRequestConfirm(it, mode) } }
    }
    val onShowSelectedInfo: () -> Unit = remember(info) { { info.onShow(latestSelectedList) } }

    ModeAwareButtons(
        modifier = modifier,
        selectMode = selectMode,
        selectedList = currentSelectedList,
        canUnzip = canUnzip,
        archiveFolderOf = compress.folderOf,
        dialogState = dialogState,
        onConfirmOperation = onConfirmOperation,
        onSelectOperation = onSelectOperation,
        onResetSelection = onResetSelection,
        onShowInfo = onShowSelectedInfo,
        transfer = transfer,
    )
    BottomButtonDialogHost(
        dialogState = dialogState,
        selectedList = currentSelectedList,
        info = info,
        onSubmitSelection = onSubmitSelection,
        compress = compress,
        rename = rename,
        pendingRename = pendingRename,
        onDelete = onDelete,
    )
}
