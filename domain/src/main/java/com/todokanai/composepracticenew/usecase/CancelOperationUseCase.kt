package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.operation.FileOperationOrchestrator

/** 진행 중인 파일 작업을 취소하는 UseCase. 취소한 작업의 진행 알림 제거와 취소 메시지는 FileOperationOrchestrator가 맡는다. */
class CancelOperationUseCase(private val orchestrator: FileOperationOrchestrator) {
    /** [instanceId] 작업을 취소한다. 이미 끝난 작업이면 아무것도 하지 않는다. */
    fun cancel(instanceId: Int) = orchestrator.cancel(instanceId)
}
