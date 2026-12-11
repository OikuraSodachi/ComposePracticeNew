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

/**
 * 확인을 누르면 작업은 확정이므로 그때 선택을 꺼내 비운다 — 충돌 검사와 실행은 ViewModel 쪽이 화면과 무관하게 끝까지 진행한다.
 * @param selectedList 이 컴포저블에서 읽어 선택 변경 시 리컴포지션을 하단 버튼 영역으로 한정한다
 */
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

    // rememberUpdatedState — 람다를 재생성하지 않고 실행 시점에 최신 선택 목록을 읽도록 보장
    val latestSelectedList by rememberUpdatedState(currentSelectedList)

    val onConfirmOperation: (SelectMode.LocalOperation) -> Unit = remember(onRequestConfirm, onSubmitSelection) {
        { mode -> onSubmitSelection()?.let { onRequestConfirm(it, mode) } }
    }
    // info를 키로 — 선택 목록은 rememberUpdatedState로 실행 시점에 읽고, 콜백 묶음이 바뀔 때만 람다를 새로 만든다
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
