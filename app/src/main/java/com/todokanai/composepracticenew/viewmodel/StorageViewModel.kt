package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.RemoteStorageInputCheck
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.ui.model.RemoteStorageInput
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.StorageHolderItem
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.remoteStorageListFailureTextOf
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import com.todokanai.composepracticenew.usecase.StorageVolumeUseCase
import com.todokanai.composepracticenew.tools.PendingRequest
import com.todokanai.composepracticenew.ui.model.StorageExit
import com.todokanai.inputpolicy.ExhaustLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StorageViewModel @Inject constructor(
    storageVolumeUseCase: StorageVolumeUseCase,
    private val remoteStorageUseCase: RemoteStorageUseCase,
    private val remoteConnectionUseCase: RemoteConnectionUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    private val localNavigator: FileNavigatorUseCase,
    connectFailureReportUseCase: ConnectFailureReportUseCase,
    private val writeFailureReportUseCase: RemoteStorageWriteFailureReportUseCase
) : ViewModel() {

    data class UiState(
        val storageList: List<StorageHolderItem> = emptyList(),
        val remoteStorageList: RemoteStorageListDisplay = RemoteStorageListDisplay.Loaded(emptyList()),
        val lastLoadedRemoteStorageList: List<RemoteStorageItem> = emptyList()
    )

    sealed interface RemoteStorageListDisplay {
        data class Loaded(val items: List<RemoteStorageItem>) : RemoteStorageListDisplay

        data class Failed(val text: UiText) : RemoteStorageListDisplay
    }

    private val opening = ExhaustLauncher(viewModelScope)

    val isOpening: StateFlow<Boolean> = combine(connectionStateUseCase.isConnecting, opening.isRunning) { session, task -> session || task }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var visit = 0

    private val connectFailureNotice = ConnectFailureNotice(connectFailureReportUseCase)

    val connectFailureDialog: StateFlow<ConnectFailureDialog?> = connectFailureNotice.dialog

    fun dismissConnectFailureDialog() = connectFailureNotice.dismissDialog()

    private val pendingExit = PendingRequest<StorageExit>()

    val exitRequest: StateFlow<StorageExit?> = pendingExit.request

    fun onExitHandled(exit: StorageExit) = pendingExit.consume(exit)

    fun onScreenLeft() {
        visit++
        pendingExit.clear()
    }

    private var heldRemoteList = RemoteList(RemoteStorageListDisplay.Loaded(emptyList()), emptyList())

    private val remoteList = flow {
        emitAll(
            remoteStorageUseCase.getAll()
                .scan(heldRemoteList, ::nextRemoteList)
                .drop(1)
                .onEach { heldRemoteList = it }
        )
    }

    private fun nextRemoteList(previous: RemoteList, listing: RemoteStorageListing): RemoteList = when (listing) {
        is RemoteStorageListing.Loaded -> listing.items.map { RemoteStorageItem.from(it) }.let { items ->
            RemoteList(display = RemoteStorageListDisplay.Loaded(items), lastLoaded = items)
        }
        is RemoteStorageListing.Failed -> previous.copy(display = RemoteStorageListDisplay.Failed(remoteStorageListFailureTextOf(listing.reason)))
    }

    val uiState: StateFlow<UiState> = combine(
        storageVolumeUseCase.storageList,
        remoteList
    ) { storageList, remote ->
        UiState(
            storageList = storageList.map { StorageHolderItem.from(it) },
            remoteStorageList = remote.display,
            lastLoadedRemoteStorageList = remote.lastLoaded
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState()
    )

    fun openLocalStorage(path: String) = launchOpening {
        if (localNavigator.setPath(path) == NavigateResult.Navigated) StorageExit.LOCAL_LIST else null
    }

    fun remoteStorageInputViolations(input: RemoteStorageInput): Set<RemoteStorageInputError> =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> emptySet()
            is RemoteStorageInputCheck.Invalid -> check.errors
        }

    fun addRemoteStorage(input: RemoteStorageInput) {
        val valid = validInputOf(input)
        viewModelScope.launch {
            reportIfFailed(RemoteStorageWriteAction.SAVE, remoteStorageUseCase.save(valid))
        }
    }

    fun updateRemoteStorage(input: RemoteStorageInput) {
        if (opening.isRunning.value) return
        val valid = validInputOf(input)
        viewModelScope.launch {
            reportIfFailed(RemoteStorageWriteAction.SAVE, remoteStorageUseCase.save(valid))
        }
    }

    private fun validInputOf(input: RemoteStorageInput): RemoteStorageInputCheck.Valid =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> check
            is RemoteStorageInputCheck.Invalid -> error("확인을 허용한 입력이 저장 직전 검증에 실패했다: ${check.errors}")
        }

    fun deleteRemoteStorage(item: RemoteStorageItem) {
        if (opening.isRunning.value) return
        viewModelScope.launch { reportIfFailed(RemoteStorageWriteAction.DELETE, remoteStorageUseCase.delete(item.toDomain())) }
    }

    private fun reportIfFailed(action: RemoteStorageWriteAction, result: RemoteStorageWriteResult) {
        when (result) {
            RemoteStorageWriteResult.Written -> Unit
            is RemoteStorageWriteResult.Failed -> writeFailureReportUseCase.report(RemoteStorageWriteFailureAlert(action, result.reason))
        }
    }

    fun setPath(item: RemoteStorageItem) = launchOpening {
        when (val result = remoteConnectionUseCase.connectAndNavigate(item.toDomain())) {
            ConnectResult.Connected -> StorageExit.REMOTE_LIST
            is ConnectResult.Failed -> {
                connectFailureNotice.report(result.reason)
                null
            }
        }
    }

    private fun launchOpening(task: suspend () -> StorageExit?) {
        val startedVisit = visit
        opening.launch {
            val exit = task()
            if (exit != null && startedVisit == visit) pendingExit.post(exit)
        }
    }

    private data class RemoteList(val display: RemoteStorageListDisplay, val lastLoaded: List<RemoteStorageItem>)
}
