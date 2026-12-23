package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.ui.model.AppNotice
import com.todokanai.composepracticenew.ui.model.OperationNotice
import com.todokanai.composepracticenew.usecase.ConnectFailureAlertUseCase
import com.todokanai.composepracticenew.usecase.ConnectionLossNoticeUseCase
import com.todokanai.composepracticenew.usecase.OperationNoticeUseCase
import com.todokanai.composepracticenew.usecase.PreferenceFailureUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageResetUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureAlertUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppNoticeViewModel @Inject constructor(
    private val operationNoticeUseCase: OperationNoticeUseCase,
    private val connectionLossNoticeUseCase: ConnectionLossNoticeUseCase,
    private val preferenceFailureUseCase: PreferenceFailureUseCase,
    private val connectFailureAlertUseCase: ConnectFailureAlertUseCase,
    private val remoteStorageWriteFailureAlertUseCase: RemoteStorageWriteFailureAlertUseCase,
    private val remoteStorageResetUseCase: RemoteStorageResetUseCase
) : ViewModel() {

    suspend fun showNotices(show: suspend (AppNotice) -> Unit): Nothing = coroutineScope {
        launch { preferenceFailureUseCase.deliver { show(AppNotice.PreferenceFailed(it)) } }
        launch { operationNoticeUseCase.deliver { show(AppNotice.Operation(OperationNotice.from(it))) } }
        launch { connectionLossNoticeUseCase.deliver { show(AppNotice.ConnectionLost) } }
        launch { remoteStorageWriteFailureAlertUseCase.deliver { show(AppNotice.RemoteStorageWriteFailed(it.action, it.reason)) } }
        launch { remoteStorageResetUseCase.deliver { show(AppNotice.RemoteStorageListReset) } }
        connectFailureAlertUseCase.deliver { show(AppNotice.ConnectFailed(it)) }
    }
}
