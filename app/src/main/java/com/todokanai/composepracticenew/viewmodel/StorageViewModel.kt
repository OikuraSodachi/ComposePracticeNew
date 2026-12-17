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

    /**
     * FTP 세션의 연결 중 상태는 로그인 직후 false가 되어 루트 이동·저장 구간을 덮지 못하므로, 작업 전체를 이 실행기의 `isRunning`으로 따로 표시한다.
     */
    private val opening = ExhaustLauncher(viewModelScope)

    val isOpening: StateFlow<Boolean> = combine(connectionStateUseCase.isConnecting, opening.isRunning) { session, task -> session || task }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 열기 작업은 시작할 때의 방문 번호와 같을 때만 이동을 요청한다 — 떠난 뒤 끝난 작업의 요청이 남아 저장소 화면으로 돌아오자마자 다시 넘어가지 않도록. 메인 스레드에서만 읽고 쓴다. */
    private var visit = 0

    private val connectFailureNotice = ConnectFailureNotice(connectFailureReportUseCase)

    val connectFailureDialog: StateFlow<ConnectFailureDialog?> = connectFailureNotice.dialog

    fun dismissConnectFailureDialog() = connectFailureNotice.dismissDialog()

    /** [exitRequest]의 원본. 화면이 처리했다고 알릴 때까지 보관한다 — 연결 중 회전하거나 백그라운드로 가도 넘어가라는 요청을 잃지 않도록(#534). */
    private val pendingExit = PendingRequest<StorageExit>()

    /** 고른 저장소를 연 뒤 넘어갈 목록 화면. 넘어갈 곳이 없으면 null. 로컬 이동이 거부되거나 원격 연결에 실패하면 요청하지 않는다. */
    val exitRequest: StateFlow<StorageExit?> = pendingExit.request

    fun onExitHandled(exit: StorageExit) = pendingExit.consume(exit)

    /**
     * 저장소 화면이 다른 화면으로 떠났다고 알린다(백그라운드·회전은 해당하지 않는다). 처리하지 않은 이동 요청을 버리고,
     * 진행 중인 열기 작업이 끝나도 이동을 요청하지 않게 한다. 작업 자체(경로 설정·연결)는 끝까지 진행한다.
     */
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

    /**
     * 이동했을 때만 로컬 목록으로 넘어가라고 요청한다([exitRequest]) — 이동이 거부됐는데 목록 화면으로 넘어가 이전 폴더를 고른 저장소처럼 보이지 않도록. 거부는 탐색 저장소가 알린다.
     */
    fun openLocalStorage(path: String) = launchOpening {
        if (localNavigator.setPath(path) == NavigateResult.Navigated) StorageExit.LOCAL_LIST else null
    }

    fun remoteStorageInputViolations(input: RemoteStorageInput): Set<RemoteStorageInputError> =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> emptySet()
            is RemoteStorageInputCheck.Invalid -> check.errors
        }

    /** 위반한 규칙이 없는 접속 정보로 원격 스토리지를 추가한다. 규칙을 위반한 입력이면 구현 오류로 실패한다. */
    fun addRemoteStorage(input: RemoteStorageInput) {
        val valid = validInputOf(input)
        viewModelScope.launch {
            reportIfFailed(RemoteStorageWriteAction.SAVE, remoteStorageUseCase.save(valid))
        }
    }

    /** 기존 원격 스토리지 접속 정보를 위반한 규칙이 없는 값으로 수정한다. 열기 작업이 진행 중이면 무시하고, 규칙을 위반한 입력이면 구현 오류로 실패한다. */
    fun updateRemoteStorage(input: RemoteStorageInput) {
        if (opening.isRunning.value) return
        val valid = validInputOf(input)
        viewModelScope.launch {
            reportIfFailed(RemoteStorageWriteAction.SAVE, remoteStorageUseCase.save(valid))
        }
    }

    /**
     * [input]을 검증해 저장에 넘길 값을 돌려준다. 화면은 위반이 없을 때만 확인을 허용하므로, 위반하면 저장하지 않고 닫히는 대신 구현 오류로 실패한다.
     * @return 검증을 통과한 값
     */
    private fun validInputOf(input: RemoteStorageInput): RemoteStorageInputCheck.Valid =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> check
            is RemoteStorageInputCheck.Invalid -> error("확인을 허용한 입력이 저장 직전 검증에 실패했다: ${check.errors}")
        }

    /** 열기 작업이 진행 중이면 무시한다 — 삭제한 서버로 연결이 이어지거나 그 id가 마지막 연결 서버로 저장되지 않게 한다. */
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
