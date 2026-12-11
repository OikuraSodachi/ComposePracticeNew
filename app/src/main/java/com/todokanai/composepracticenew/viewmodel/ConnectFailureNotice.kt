package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.ui.model.ConnectFailureDialog
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 다시 시도하면 될 수 있는 실패는 서버의 거부와 네트워크 문제를 나누지 않고(#408) 알림함으로 보낸다 — 받을 화면이 없을 때 실패해도 잃지 않도록(#371).
 * ViewModel이 구성(composition)으로 보유해 다이얼로그 상태가 구성 변경 후에도 유지된다.
 */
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
        }
    }

    private fun notifyRetryable(alert: ConnectFailureAlert) {
        reportUseCase.report(alert)
    }

    fun dismissDialog() {
        _dialog.value = null
    }
}
