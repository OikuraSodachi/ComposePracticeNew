package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal fun OperationNoticeReporter.rejectsDestination(
    operation: RelocateOperation,
    sourceContainingDestination: String?,
    isInPlace: Boolean,
): Boolean {
    val rejection = when {
        sourceContainingDestination != null -> NoticeMessage.DestinationInsideSource(operation, sourceContainingDestination)
        isInPlace -> NoticeMessage.SameDestination(operation)
        else -> return false
    }
    report(rejection)
    return true
}
