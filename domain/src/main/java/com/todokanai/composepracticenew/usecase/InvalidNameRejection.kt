package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal fun OperationNoticeReporter.rejectsInvalidName(errors: Set<FileNameError>, displayName: String, operation: NamingOperation): Boolean {
    if (errors.isEmpty()) return false
    report(NoticeMessage.InvalidName(operation, displayName))
    return true
}
