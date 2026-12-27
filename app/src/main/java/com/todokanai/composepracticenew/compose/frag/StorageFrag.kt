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
import com.todokanai.composepracticenew.compose.dialog.UnencodableCredentialsDialog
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

@Composable
private fun StorageExitEffect(
    exitRequest: StateFlow<StorageExit?>,
    onExitHandled: (StorageExit) -> Unit,
    isCurrentScreen: () -> Boolean,
    onScreenLeft: () -> Unit,
    exitToLocalList: () -> Unit,
    exitToRemoteList: () -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (!isCurrentScreen()) onScreenLeft()
    }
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
    val isOpening by viewModel.opening.isOpening.collectAsStateWithLifecycle()
    val connectFailureDialog by viewModel.opening.connectFailureDialog.collectAsStateWithLifecycle()
    val dialogState = rememberStorageDialogState()

    StorageExitEffect(
        exitRequest = viewModel.opening.exitRequest,
        onExitHandled = viewModel.opening::onExitHandled,
        isCurrentScreen = isCurrentScreen,
        onScreenLeft = viewModel.opening::onScreenLeft,
        exitToLocalList = exitStorageFrag,
        exitToRemoteList = exitToRemoteFileFrag,
    )
    StorageDialogHost(
        dialogState = dialogState,
        remoteStorageList = uiState.value.lastLoadedRemoteStorageList,
        onAdd    = { viewModel.remoteStorageEditor.add(it) },
        onUpdate = { viewModel.remoteStorageEditor.update(it) },
        onDelete = { viewModel.remoteStorageEditor.delete(it) },
        violations = viewModel.remoteStorageEditor::inputViolations,
    )
    when (connectFailureDialog) {
        ConnectFailureDialog.UNREADABLE_SERVER -> UnreadableServerDialog(onDismiss = viewModel.opening::dismissConnectFailureDialog)
        ConnectFailureDialog.BINARY_TYPE_REFUSED -> BinaryTypeRefusedDialog(onDismiss = viewModel.opening::dismissConnectFailureDialog)
        ConnectFailureDialog.INVALID_PORT -> InvalidPortDialog(onDismiss = viewModel.opening::dismissConnectFailureDialog)
        ConnectFailureDialog.CREDENTIALS_UNENCODABLE -> UnencodableCredentialsDialog(onDismiss = viewModel.opening::dismissConnectFailureDialog)
        null -> Unit
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column {
            StorageMenuButtons(
                modifier = Modifier,
                onAddRemoteStorage = { dialogState.openAdd() },
                exit = onExit
            )
            val listEnabled = !isOpening
            LazyColumn(modifier = modifier.fillMaxSize()) {
                items(uiState.value.storageList, key = { it.absolutePath }) { storage ->
                    StorageHolder(
                        modifier = Modifier.clickable(enabled = listEnabled, onClick = dropUnlessResumed { viewModel.opening.openLocalStorage(storage.absolutePath) }),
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
                            onClick = dropUnlessResumed { viewModel.opening.openRemoteStorage(remote) },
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
