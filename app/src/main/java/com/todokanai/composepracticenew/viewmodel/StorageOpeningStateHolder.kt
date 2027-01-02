package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.tools.PendingRequest
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.StorageExit
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class StorageOpeningStateHolder(
    scope: CoroutineScope,
    private val remoteConnectionUseCase: RemoteConnectionUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    private val localNavigator: FileNavigatorUseCase,
    connectFailureReportUseCase: ConnectFailureReportUseCase,
) {

    private val opening = ExhaustLauncher(scope)

    val isOpeningTaskRunning: StateFlow<Boolean> = opening.isRunning

    val isOpening: StateFlow<Boolean> = combine(connectionStateUseCase.isConnecting, opening.isRunning) { session, task -> session || task }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)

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

    fun openLocalStorage(path: String) = launchOpening {
        if (localNavigator.setPath(path) == NavigateResult.Navigated) StorageExit.LOCAL_LIST else null
    }

    fun openRemoteStorage(item: RemoteStorageItem) = launchOpening {
        when (val result = remoteConnectionUseCase.connectAndNavigate(item.toDomain().server)) {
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
}
