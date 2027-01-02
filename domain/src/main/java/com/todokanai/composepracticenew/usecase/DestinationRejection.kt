package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal fun OperationNoticeReporter.rejectsDestination(
    operation: RelocateOperation,
    containingSourceName: String?,
    isInPlace: Boolean,
): Boolean {
    val rejection = when {
        containingSourceName != null -> NoticeMessage.DestinationInsideSource(operation, containingSourceName)
        isInPlace -> NoticeMessage.SameDestination(operation)
        else -> return false
    }
    report(rejection)
    return true
}
