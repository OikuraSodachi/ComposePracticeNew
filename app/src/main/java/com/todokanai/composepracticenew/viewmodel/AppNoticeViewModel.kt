package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.model.OperationNotice as DomainOperationNotice
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.ui.model.AppNotice
import com.todokanai.composepracticenew.ui.model.OperationNotice
import com.todokanai.composepracticenew.usecase.NoticeDeliveryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppNoticeViewModel @Inject constructor(
    private val operationNoticeUseCase: NoticeDeliveryUseCase<DomainOperationNotice>,
    private val connectionLossNoticeUseCase: NoticeDeliveryUseCase<ConnectionLossNotice>,
    private val preferenceFailureUseCase: NoticeDeliveryUseCase<PreferenceFailure>,
    private val connectFailureAlertUseCase: NoticeDeliveryUseCase<ConnectFailureAlert>,
    private val remoteStorageWriteFailureAlertUseCase: NoticeDeliveryUseCase<RemoteStorageWriteFailureAlert>,
    private val remoteStorageResetUseCase: NoticeDeliveryUseCase<RemoteStorageReset>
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
