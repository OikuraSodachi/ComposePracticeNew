package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter

class RemoteStorageWriteFailureReportUseCase(private val reporter: RemoteStorageWriteFailureReporter) {
    fun report(alert: RemoteStorageWriteFailureAlert) = reporter.report(alert)
}
