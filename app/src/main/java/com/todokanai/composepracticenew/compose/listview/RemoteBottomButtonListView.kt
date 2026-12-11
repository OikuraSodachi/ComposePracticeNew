package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.ConfirmButtons
import com.todokanai.composepracticenew.ui.model.PendingRename
import com.todokanai.composepracticenew.ui.model.RemoteSelectMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

/**
 * @param selectedList 선택 목록을 반환하는 함수 — 이 컴포저블에서 읽어 선택 변경 시 리컴포지션을 하단 버튼 영역으로 한정한다
 */
@Composable
fun RemoteBottomButtonListView(
    modifier: Modifier,
    selectMode: RemoteSelectMode,
    onResetSelection: () -> Unit,
    onSubmitSelection: () -> SubmittedSelection?,
    selectedList: () -> List<FileHolderItem>,
    rename: RenameActions<FileHolderItem, SubmittedItem>,
    pendingRename: PendingRename?,
    onDelete: (SubmittedSelection) -> Unit,
    onEnterDownloadMode: () -> Unit,
    onConfirmUpload: () -> Unit,
) {
    val currentSelectedList = selectedList()
    val dialogState = rememberRemoteBottomButtonDialogState()

    val strRemoteDownload = stringResource(R.string.btn_remote_download)
    val strRemoteDelete   = stringResource(R.string.btn_remote_delete)
    val strRemoteRename   = stringResource(R.string.btn_remote_rename)

    SelectionEntryDialogs(
        openId = dialogState.openId,
        selectedList = currentSelectedList,
        entryActions = dialogState.entryActions,
        onSubmitSelection = onSubmitSelection,
        rename = rename,
        pendingRename = pendingRename,
        onDelete = onDelete,
    )

    when (selectMode) {
        SelectMode.MultiSelect -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onEnterDownloadMode) { Text(strRemoteDownload) }
                TextButton(
                    enabled = currentSelectedList.isNotEmpty(),
                    onClick = dialogState.entryActions::openDelete
                ) { Text(strRemoteDelete) }
                TextButton(
                    enabled = currentSelectedList.size == 1,
                    onClick = dialogState.entryActions::openRename
                ) { Text(strRemoteRename) }
            }
        }
        is SelectMode.Upload -> {
            ConfirmButtons(
                modifier = modifier,
                // 선택 초기화는 실제 실행 시점에 coordinator가 담당 — 충돌 확인을 취소하면 업로드 확인 모드가 유지된다
                confirm = onConfirmUpload,
                cancel = onResetSelection,
                confirmLabelRes = selectMode.labelRes
            )
        }
        SelectMode.Default -> Unit
    }
}
