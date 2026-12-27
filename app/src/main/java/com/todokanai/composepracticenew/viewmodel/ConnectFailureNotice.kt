package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConnectFailureNotice(private val reportUseCase: ConnectFailureReportUseCase) {

    private val _dialog = MutableStateFlow<ConnectFailureDialog?>(null)
    val dialog: StateFlow<ConnectFailureDialog?> = _dialog.asStateFlow()

    fun report(reason: ConnectFailureReason) {
        when (reason) {
            ConnectFailureReason.CONNECTION_FAILED -> notifyRetryable(ConnectFailureAlert.CONNECTION_FAILED)
            ConnectFailureReason.TIMED_OUT -> notifyRetryable(ConnectFailureAlert.TIMED_OUT)
            ConnectFailureReason.HOST_NOT_FOUND -> notifyRetryable(ConnectFailureAlert.HOST_NOT_FOUND)
            ConnectFailureReason.UNREACHABLE -> notifyRetryable(ConnectFailureAlert.UNREACHABLE)
            ConnectFailureReason.LOGIN_REFUSED -> notifyRetryable(ConnectFailureAlert.LOGIN_REFUSED)
            ConnectFailureReason.LISTING_FORMAT_UNKNOWN -> _dialog.value = ConnectFailureDialog.UNREADABLE_SERVER
            ConnectFailureReason.BINARY_TYPE_REFUSED -> _dialog.value = ConnectFailureDialog.BINARY_TYPE_REFUSED
            ConnectFailureReason.INVALID_PORT -> _dialog.value = ConnectFailureDialog.INVALID_PORT
            ConnectFailureReason.CREDENTIALS_UNENCODABLE -> _dialog.value = ConnectFailureDialog.CREDENTIALS_UNENCODABLE
        }
    }

    private fun notifyRetryable(alert: ConnectFailureAlert) {
        reportUseCase.report(alert)
    }

    fun dismissDialog() {
        _dialog.value = null
    }
}
