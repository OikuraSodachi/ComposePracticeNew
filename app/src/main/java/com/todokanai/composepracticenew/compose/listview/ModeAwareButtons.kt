package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.BottomButtonAction
import com.todokanai.composepracticenew.compose.BottomButtons
import com.todokanai.composepracticenew.compose.ConfirmButtons
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogState
import com.todokanai.composepracticenew.viewmodel.LocalSelectionActions

private fun operationAction(
    operation: SelectMode.LocalOperation,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
) = BottomButtonAction(operation.labelRes) { onSelectOperation(operation) }

private fun multiSelectPrimaryActions(
    dialogState: BottomButtonDialogState,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
): List<BottomButtonAction> = listOf(
    operationAction(SelectMode.LocalOperation.Move, onSelectOperation),
    operationAction(SelectMode.LocalOperation.Copy, onSelectOperation),
    BottomButtonAction(R.string.btn_delete, dialogState.entryActions::openDelete),
)

internal fun multiSelectMoreActions(
    selectedList: List<FileHolderItem>,
    selectionActions: LocalSelectionActions,
    dialogState: BottomButtonDialogState,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
    onShowInfo: () -> Unit,
    onUpload: () -> Unit,
): List<BottomButtonAction> = buildList {
    selectionActions.compressFolder?.let { folder -> add(BottomButtonAction(R.string.btn_zip) { dialogState.openCompress(folder) }) }
    add(BottomButtonAction(R.string.btn_info, onShowInfo))
    add(BottomButtonAction(R.string.btn_upload, onUpload))
    if (selectedList.size == 1) add(BottomButtonAction(R.string.btn_rename, dialogState.entryActions::openRename))
    if (selectionActions.canUnzip) {
        add(operationAction(SelectMode.LocalOperation.Unzip, onSelectOperation))
        add(operationAction(SelectMode.LocalOperation.UnzipHere, onSelectOperation))
    }
}

@Composable
fun ModeAwareButtons(
    modifier: Modifier,
    selectMode: LocalSelectMode,
    selectedList: List<FileHolderItem>,
    selectionActions: LocalSelectionActions,
    dialogState: BottomButtonDialogState,
    onConfirmOperation: (SelectMode.LocalOperation) -> Unit,
    onSelectOperation: (SelectMode.LocalOperation) -> Unit,
    onResetSelection: () -> Unit,
    onShowInfo: () -> Unit,
    transfer: LocalTransferActions,
) {
    when (selectMode) {
        SelectMode.Default -> Unit
        SelectMode.MultiSelect -> {
            val primaryActions = remember(dialogState, onSelectOperation) {
                multiSelectPrimaryActions(dialogState, onSelectOperation)
            }
            val moreActions = remember(selectedList, selectionActions, dialogState, onSelectOperation, onShowInfo, transfer) {
                multiSelectMoreActions(selectedList, selectionActions, dialogState, onSelectOperation, onShowInfo, transfer.onEnterUploadMode)
            }
            BottomButtons(
                modifier = modifier,
                primaryActions = primaryActions,
                moreActions = moreActions,
            )
        }
        is SelectMode.LocalOperation -> ConfirmButtons(
            modifier = modifier,
            confirm = { onConfirmOperation(selectMode) },
            cancel = onResetSelection,
            confirmLabelRes = selectMode.labelRes
        )
        is LocalTransferMode -> ConfirmButtons(
            modifier = modifier,
            confirm = transfer.onConfirmTransfer,
            cancel = onResetSelection,
            confirmLabelRes = selectMode.labelRes
        )
    }
}
