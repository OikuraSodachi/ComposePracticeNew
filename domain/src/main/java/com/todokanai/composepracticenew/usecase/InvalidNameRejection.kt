package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NamingOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal fun OperationNoticeReporter.entryNameOrReject(name: String, errors: Set<FileNameError>, operation: NamingOperation, displayName: String = name): EntryName? {
    val entryName = EntryName.of(name)?.takeIf { errors.isEmpty() }
    if (entryName == null) report(NoticeMessage.InvalidName(operation, displayName))
    return entryName
}
