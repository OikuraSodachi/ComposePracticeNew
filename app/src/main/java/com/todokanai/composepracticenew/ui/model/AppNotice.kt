package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert

/**
 * 알림함마다 종류를 하나씩 두어, 알림함을 더하면 문구와 보여 주는 시간을 정하는 when이 컴파일 오류로 알려 준다(#449).
 */
@Immutable
sealed interface AppNotice {

    data class PreferenceFailed(val failure: PreferenceFailure) : AppNotice

    data class Operation(val notice: OperationNotice) : AppNotice

    data object ConnectionLost : AppNotice

    /** 다시 시도하면 될 수 있는 원격 연결 실패. */
    data class ConnectFailed(val alert: ConnectFailureAlert) : AppNotice

    data class RemoteStorageWriteFailed(val alert: RemoteStorageWriteFailureAlert) : AppNotice
}

fun appNoticeTextOf(notice: AppNotice): UiText = when (notice) {
    is AppNotice.PreferenceFailed -> UiText.Resource(preferenceFailureMessage(notice.failure))
    is AppNotice.Operation -> notice.notice.message
    AppNotice.ConnectionLost -> UiText.Resource(R.string.notice_connection_lost)
    is AppNotice.ConnectFailed -> UiText.Resource(connectFailureMessage(notice.alert))
    is AppNotice.RemoteStorageWriteFailed -> remoteStorageWriteFailureTextOf(notice.alert)
}

@StringRes
private fun preferenceFailureMessage(failure: PreferenceFailure): Int = when (failure) {
    PreferenceFailure.READ -> R.string.toast_preference_read_failed
    PreferenceFailure.SAVE -> R.string.toast_preference_save_failed
    PreferenceFailure.RESET -> R.string.toast_preference_reset
}

@StringRes
private fun connectFailureMessage(alert: ConnectFailureAlert): Int = when (alert) {
    ConnectFailureAlert.CONNECTION_FAILED -> R.string.toast_connection_failed
    ConnectFailureAlert.TIMED_OUT -> R.string.toast_connection_timed_out
    ConnectFailureAlert.HOST_NOT_FOUND -> R.string.toast_connection_host_not_found
    ConnectFailureAlert.UNREACHABLE -> R.string.toast_connection_unreachable
    ConnectFailureAlert.LOGIN_REFUSED -> R.string.toast_connection_login_refused
}
