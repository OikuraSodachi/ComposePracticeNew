package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.RemoteStorageInputCheck
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.ui.model.RemoteStorageInput
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class RemoteStorageEditor(
    private val scope: CoroutineScope,
    private val remoteStorageUseCase: RemoteStorageUseCase,
    private val writeFailureReportUseCase: RemoteStorageWriteFailureReportUseCase,
    private val isOpeningTaskRunning: () -> Boolean,
) {

    fun inputViolations(input: RemoteStorageInput): Set<RemoteStorageInputError> =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> emptySet()
            is RemoteStorageInputCheck.Invalid -> check.errors
        }

    fun add(input: RemoteStorageInput) = save(input)

    fun update(input: RemoteStorageInput) {
        if (isOpeningTaskRunning()) return
        save(input)
    }

    fun delete(item: RemoteStorageItem) {
        if (isOpeningTaskRunning()) return
        scope.launch { reportIfFailed(RemoteStorageWriteAction.DELETE, remoteStorageUseCase.delete(item.toDomain())) }
    }

    private fun save(input: RemoteStorageInput) {
        val valid = validInputOf(input)
        scope.launch { reportIfFailed(RemoteStorageWriteAction.SAVE, remoteStorageUseCase.save(valid)) }
    }

    private fun validInputOf(input: RemoteStorageInput): RemoteStorageInputCheck.Valid =
        when (val check = remoteStorageUseCase.validateInput(input.toDomain())) {
            is RemoteStorageInputCheck.Valid -> check
            is RemoteStorageInputCheck.Invalid -> error("확인을 허용한 입력이 저장 직전 검증에 실패했다: ${check.errors}")
        }

    private fun reportIfFailed(action: RemoteStorageWriteAction, result: RemoteStorageWriteResult) {
        when (result) {
            RemoteStorageWriteResult.Written -> Unit
            is RemoteStorageWriteResult.Failed -> writeFailureReportUseCase.report(RemoteStorageWriteFailureAlert(action, result.reason))
        }
    }
}
