package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ConnectFailureAlert

interface ConnectFailureAlertReporter {
    /** 호출 스레드에서 바로 반환한다. */
    fun report(alert: ConnectFailureAlert)
}
