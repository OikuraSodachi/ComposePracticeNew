package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.RemoteNavigator
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.PendingConflict
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import com.todokanai.composepracticenew.usecase.UploadConflictCheckUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class FileTransferCoordinatorViewModel @Inject constructor(
    private val localNavigator: FileNavigatorUseCase,
    @RemoteNavigator private val remoteNavigator: FileNavigatorUseCase,
    private val remoteFileOperationUseCase: RemoteFileOperationUseCase,
    uploadConflictCheckUseCase: UploadConflictCheckUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    private val remoteSessionCheckUseCase: RemoteSessionCheckUseCase,
    archiveCopyUseCase: ArchiveCopyUseCase,
    localSelectionActionRules: LocalSelectionActionRules,
) : ViewModel() {

    private val local = SelectionStateHolder<SelectMode.LocalOperation, LocalTransferMode>()
    private val remote = SelectionStateHolder<Nothing, SelectMode.Upload>()

    val localEditor: SelectionEditor = local

    val remoteEditor: SelectionEditor = remote

    val localSelection: StateFlow<SelectionState<SelectMode.LocalOperation, LocalTransferMode>> = local.state

    val localSelectionActions: StateFlow<LocalSelectionActions> = local.state
        .map(localSelectionActionRules::actionsFor)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LocalSelectionActions.None)

    val remoteSelection: StateFlow<SelectionState<Nothing, SelectMode.Upload>> = remote.state

    private val uploadConfirmation = UploadConfirmation(
        scope = viewModelScope,
        uploadConflictCheckUseCase = uploadConflictCheckUseCase,
        remoteNavigator = remoteNavigator,
        restoreReceiving = remote::restoreReceiving,
        upload = ::upload,
    )

    private val localTransfers = LocalTransferExecutor(remoteFileOperationUseCase, archiveCopyUseCase, refreshLocal = { localNavigator.refresh() })

    val uploadConflict: StateFlow<PendingConflict?> = uploadConfirmation.conflict

    val uploadCheckId: StateFlow<Long?> = uploadConfirmation.frontCheckId

    val remoteSwitchVisible: StateFlow<Boolean> = remoteSessionCheckUseCase.sessionPresence
        .stateIn(viewModelScope, SharingStarted.Eagerly, remoteSessionCheckUseCase.hasSession())

    init {
        connectionStateUseCase.connectionState
            .filter { it == RemoteConnectionState.Lost }
            .onEach { discardRemoteSessionState() }
            .launchIn(viewModelScope)
        localNavigator.listing
            .onEach { local.followListing(it, StorageKind.LOCAL) }
            .launchIn(viewModelScope)
        remoteNavigator.listing
            .onEach { remote.followListing(it, StorageKind.REMOTE) }
            .launchIn(viewModelScope)
    }

    fun enterLocalOperation(operation: SelectMode.LocalOperation) = local.enterOperation(operation)

    fun enterUploadMode(): Boolean {
        if (!remoteSessionCheckUseCase.checkUploadEntry()) return false
        val submitted = local.submit() ?: return false
        remote.receive(SelectMode.Upload(submitted.items))
        return true
    }

    fun enterDownloadMode(): Boolean {
        val submitted = remote.submit() ?: return false
        local.receive(SelectMode.Download(submitted.items))
        return true
    }

    fun enterArchiveCopy(selection: ArchiveEntrySelection<ArchiveEntryKey>) = local.receive(SelectMode.ArchiveCopy(selection))

    fun confirmLocalTransfer() {
        val transfer = (local.state.value as? SelectionState.Receiving)?.transfer ?: return
        val destPath = localNavigator.currentPath ?: return
        localTransfers.run(transfer, destPath)
        local.reset()
    }

    fun confirmUpload() {
        val waiting = remote.takeReceiving() ?: return
        uploadConfirmation.confirm(waiting)
    }

    fun cancelUploadCheck(checkId: Long) = uploadConfirmation.cancelCheck(checkId)

    fun hasRemoteSession(): Boolean = remoteSessionCheckUseCase.hasSession()

    private fun discardRemoteSessionState() {
        local.discardReceiving(::dependsOnRemoteSession)
        uploadConfirmation.discardAll()
        remote.reset()
    }

    private fun dependsOnRemoteSession(transfer: LocalTransferMode): Boolean = when (transfer) {
        is SelectMode.Download -> true
        is SelectMode.ArchiveCopy -> false
    }

    fun resolveUploadConflict(conflictId: Long, resolution: ConflictResolution) = uploadConfirmation.resolve(conflictId, resolution)

    private fun upload(items: List<FileHolderItem>, remoteDestPath: String) {
        remoteFileOperationUseCase.upload(
            items = items.map { it.toDomain() },
            remoteDestPath = remoteDestPath,
            onRefresh = { remoteNavigator.refresh() }
        )
    }
}
