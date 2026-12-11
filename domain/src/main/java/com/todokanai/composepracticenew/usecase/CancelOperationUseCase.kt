package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.operation.FileOperationOrchestrator

class CancelOperationUseCase(private val orchestrator: FileOperationOrchestrator) {
    fun cancel(instanceId: Int) = orchestrator.cancel(instanceId)
}
