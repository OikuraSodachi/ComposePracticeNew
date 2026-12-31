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
            ConnectFailureReason.ConnectionFailed -> notifyRetryable(ConnectFailureAlert.ConnectionFailed)
            ConnectFailureReason.TimedOut -> notifyRetryable(ConnectFailureAlert.TimedOut)
            ConnectFailureReason.HostNotFound -> notifyRetryable(ConnectFailureAlert.HostNotFound)
            ConnectFailureReason.Unreachable -> notifyRetryable(ConnectFailureAlert.Unreachable)
            is ConnectFailureReason.ServiceUnavailable -> notifyRetryable(ConnectFailureAlert.ServiceUnavailable(reason.reply))
            is ConnectFailureReason.LoginRefused -> notifyRetryable(ConnectFailureAlert.LoginRefused(reason.reply))
            ConnectFailureReason.ListingFormatUnknown -> _dialog.value = ConnectFailureDialog.UnreadableServer
            is ConnectFailureReason.BinaryTypeRefused -> _dialog.value = ConnectFailureDialog.BinaryTypeRefused(reason.reply)
            ConnectFailureReason.InvalidPort -> _dialog.value = ConnectFailureDialog.InvalidPort
            ConnectFailureReason.CredentialsUnencodable -> _dialog.value = ConnectFailureDialog.CredentialsUnencodable
        }
    }

    private fun notifyRetryable(alert: ConnectFailureAlert) {
        reportUseCase.report(alert)
    }

    fun dismissDialog() {
        _dialog.value = null
    }
}
