package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction

@Immutable
sealed interface AppNotice {

    data class PreferenceFailed(val failure: PreferenceFailure) : AppNotice

    data class Operation(val notice: OperationNotice) : AppNotice

    data object ConnectionLost : AppNotice

    data class ConnectFailed(val alert: ConnectFailureAlert) : AppNotice

    data class RemoteStorageWriteFailed(val action: RemoteStorageWriteAction, val reason: RemoteStorageStoreFailure) : AppNotice

    data object RemoteStorageListReset : AppNotice
}

fun appNoticeTextOf(notice: AppNotice): UiText = when (notice) {
    is AppNotice.PreferenceFailed -> UiText.Resource(preferenceFailureMessage(notice.failure))
    is AppNotice.Operation -> notice.notice.message
    AppNotice.ConnectionLost -> UiText.Resource(R.string.notice_connection_lost)
    is AppNotice.ConnectFailed -> connectFailureTextOf(notice.alert)
    is AppNotice.RemoteStorageWriteFailed -> remoteStorageWriteFailureTextOf(notice.action, notice.reason)
    AppNotice.RemoteStorageListReset -> UiText.Resource(R.string.notice_remote_storage_list_reset)
}

@StringRes
private fun preferenceFailureMessage(failure: PreferenceFailure): Int = when (failure) {
    PreferenceFailure.READ -> R.string.toast_preference_read_failed
    PreferenceFailure.SAVE -> R.string.toast_preference_save_failed
    PreferenceFailure.RESET -> R.string.toast_preference_reset
}

private fun connectFailureTextOf(alert: ConnectFailureAlert): UiText = when (alert) {
    ConnectFailureAlert.ConnectionFailed -> UiText.Resource(R.string.toast_connection_failed)
    ConnectFailureAlert.TimedOut -> UiText.Resource(R.string.toast_connection_timed_out)
    ConnectFailureAlert.HostNotFound -> UiText.Resource(R.string.toast_connection_host_not_found)
    ConnectFailureAlert.Unreachable -> UiText.Resource(R.string.toast_connection_unreachable)
    is ConnectFailureAlert.ServiceUnavailable -> UiText.Resource(R.string.toast_connection_service_unavailable, listOf(alert.reply))
    is ConnectFailureAlert.LoginRefused -> UiText.Resource(R.string.toast_connection_login_refused, listOf(alert.reply))
}
