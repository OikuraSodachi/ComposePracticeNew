package com.todokanai.composepracticenew.compose.frag

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.todokanai.composepracticenew.compose.PendingRequestEffect
import com.todokanai.composepracticenew.compose.StorageMenuButtons
import com.todokanai.composepracticenew.compose.dialog.AddRemoteStorageDialog
import com.todokanai.composepracticenew.compose.dialog.BinaryTypeRefusedDialog
import com.todokanai.composepracticenew.compose.dialog.DeleteDialog
import com.todokanai.composepracticenew.compose.dialog.InvalidPortDialog
import com.todokanai.composepracticenew.compose.dialog.UnreadableServerDialog
import com.todokanai.composepracticenew.compose.holder.RemoteStorageHolder
import com.todokanai.composepracticenew.compose.holder.StorageHolder
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.ui.model.RemoteStorageInput
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.StorageExit
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.viewmodel.StorageViewModel
import kotlinx.coroutines.flow.StateFlow

/** 연결 실패는 여기서 다루지 않는다 — 화면 호스트가 앱 전역에서 알린다. */
@Composable
private fun StorageExitEffect(
    exitRequest: StateFlow<StorageExit?>,
    onExitHandled: (StorageExit) -> Unit,
    isCurrentScreen: () -> Boolean,
    onScreenLeft: () -> Unit,
    exitToLocalList: () -> Unit,
    exitToRemoteList: () -> Unit,
) {
    // RESUMED를 벗어날 때 맨 위가 다른 화면이면 떠난 것이다 — navigate()는 백스택을 먼저 바꾼 뒤 이 화면을 내린다.
    // 백그라운드·회전은 이 화면이 맨 위에 남으므로 요청을 지키고, 떠났으면 진행 중인 열기 작업의 요청까지 버린다(#542)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (!isCurrentScreen()) onScreenLeft()
    }
    // RESUMED까지 기다린다 — 떠나는 중에 넘어가지 않고, 넘어가는 중에 누른 저장소는 클릭 시점에 버린다(dropUnlessResumed, #534)
    PendingRequestEffect(exitRequest, Lifecycle.State.RESUMED, onExitHandled) { exit ->
        when (exit) {
            StorageExit.LOCAL_LIST -> exitToLocalList()
            StorageExit.REMOTE_LIST -> exitToRemoteList()
        }
    }
}

@Composable
private fun StorageDialogHost(
    dialogState: StorageDialogState,
    remoteStorageList: List<RemoteStorageItem>,
    onAdd: (RemoteStorageInput) -> Unit,
    onUpdate: (RemoteStorageInput) -> Unit,
    onDelete: (RemoteStorageItem) -> Unit,
    violations: (RemoteStorageInput) -> Set<RemoteStorageInputError>,
) {
    if (dialogState.showAddDialog) {
        AddRemoteStorageDialog(
            onConfirm = onAdd,
            onDismiss = { dialogState.dismissAdd() },
            violations = violations
        )
    }
    remoteStorageList.findById(dialogState.editingId)?.let { target ->
        AddRemoteStorageDialog(
            initialValue = target,
            onConfirm = onUpdate,
            onDismiss = { dialogState.dismissEdit() },
            violations = violations
        )
    }
    remoteStorageList.findById(dialogState.deletingId)?.let { target ->
        DeleteDialog(
            onConfirm = { onDelete(target) },
            onDismiss = { dialogState.dismissDelete() }
        )
    }
}

private fun List<RemoteStorageItem>.findById(id: Long?): RemoteStorageItem? =
    id?.let { target -> find { it.id == target } }

private const val REMOTE_LIST_FAILURE_KEY = "remote_storage_list_failure"

@Composable
private fun RemoteStorageListFailureNotice(text: UiText) {
    Text(
        text = text.asString(),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

/**
 * 스토리지 선택 화면. 로컬/원격 스토리지 목록을 표시하고 탐색 진입점을 제공한다.
 * @param exitStorageFrag 고른 로컬 스토리지 루트로 이동한 뒤 파일 목록 화면으로 넘어가는 콜백
 * @param exitToRemoteFileFrag 원격 스토리지 연결 성공 후 원격 파일 목록 화면으로 이동하는 콜백
 * @param isCurrentScreen 이 화면이 백스택 맨 위인지 판정하는 함수. 화면을 떠났는지 백그라운드로 갔는지 가른다
 * @param onExit 앱을 완전히 종료한다(원격 연결 종료를 요청한 뒤 태스크 제거).
 */
@Composable
fun StorageFrag(
    modifier: Modifier,
    exitStorageFrag: () -> Unit,
    exitToRemoteFileFrag: () -> Unit,
    isCurrentScreen: () -> Boolean,
    onExit: () -> Unit,
    viewModel: StorageViewModel = hiltViewModel()
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle()
    val isOpening by viewModel.isOpening.collectAsStateWithLifecycle()
    val connectFailureDialog by viewModel.connectFailureDialog.collectAsStateWithLifecycle()
    val dialogState = rememberStorageDialogState()

    StorageExitEffect(
        exitRequest = viewModel.exitRequest,
        onExitHandled = viewModel::onExitHandled,
        isCurrentScreen = isCurrentScreen,
        onScreenLeft = viewModel::onScreenLeft,
        exitToLocalList = exitStorageFrag,
        exitToRemoteList = exitToRemoteFileFrag,
    )
    StorageDialogHost(
        dialogState = dialogState,
        remoteStorageList = uiState.value.lastLoadedRemoteStorageList,
        onAdd    = { viewModel.addRemoteStorage(it) },
        onUpdate = { viewModel.updateRemoteStorage(it) },
        onDelete = { viewModel.deleteRemoteStorage(it) },
        violations = viewModel::remoteStorageInputViolations,
    )
    when (connectFailureDialog) {
        ConnectFailureDialog.UNREADABLE_SERVER -> UnreadableServerDialog(onDismiss = viewModel::dismissConnectFailureDialog)
        ConnectFailureDialog.BINARY_TYPE_REFUSED -> BinaryTypeRefusedDialog(onDismiss = viewModel::dismissConnectFailureDialog)
        ConnectFailureDialog.INVALID_PORT -> InvalidPortDialog(onDismiss = viewModel::dismissConnectFailureDialog)
        null -> Unit
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column {
            StorageMenuButtons(
                modifier = Modifier,
                onAddRemoteStorage = { dialogState.openAdd() },
                exit = onExit
            )
            // 저장소를 여는 동안(로컬 경로 설정, 원격 연결)에는 목록 입력(로컬 열기, 원격 연결·수정·삭제)을 막는다 — 진행 중인 열기와
            // 다른 열기·수정·삭제가 엇갈려 먼저 연 저장소로 넘어간 뒤 경로·연결이 뒤에 누른 저장소로 바뀌거나,
            // 삭제한 서버로 연결이 이어지거나 삭제된 서버 id가 마지막 연결 서버로 저장되는 것을 막는다(#542)
            val listEnabled = !isOpening
            // 저장소 열기는 이 화면이 RESUMED일 때만 받는다(#542) — 목록 화면으로 넘어가는 중에 누른 저장소가 경로·연결을 바꾸지 않도록
            LazyColumn(modifier = modifier.fillMaxSize()) {
                items(uiState.value.storageList, key = { it.absolutePath }) { storage ->
                    StorageHolder(
                        modifier = Modifier.clickable(enabled = listEnabled, onClick = dropUnlessResumed { viewModel.openLocalStorage(storage.absolutePath) }),
                        storage = storage
                    )
                }
                when (val remoteList = uiState.value.remoteStorageList) {
                    is StorageViewModel.RemoteStorageListDisplay.Failed ->
                        item(key = REMOTE_LIST_FAILURE_KEY) { RemoteStorageListFailureNotice(remoteList.text) }
                    is StorageViewModel.RemoteStorageListDisplay.Loaded -> items(remoteList.items, key = { it.id }) { remote ->
                        RemoteStorageHolder(
                            item = remote,
                            enabled = listEnabled,
                            onClick = dropUnlessResumed { viewModel.setPath(remote) },
                            onEdit   = { dialogState.openEdit(remote) },
                            onDelete = { dialogState.openDelete(remote) }
                        )
                    }
                }
            }
        }
        if (isOpening) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
    }
}
