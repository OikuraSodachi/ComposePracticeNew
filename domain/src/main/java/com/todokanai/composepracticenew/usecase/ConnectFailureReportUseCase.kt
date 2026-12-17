package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter

class ConnectFailureReportUseCase(private val reporter: ConnectFailureAlertReporter) {
    fun report(alert: ConnectFailureAlert) = reporter.report(alert)
}
