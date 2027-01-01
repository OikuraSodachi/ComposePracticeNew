package com.todokanai.composepracticenew.notification

import com.todokanai.composepracticenew.model.FileOperationType

internal val FileOperationType.intentId: Int
    get() = when (this) {
        FileOperationType.COPY -> 20
        FileOperationType.MOVE -> 21
        FileOperationType.DELETE -> 22
        FileOperationType.REMOTE_DELETE -> 27
        FileOperationType.COMPRESS -> 23
        FileOperationType.UNZIP -> 24
        FileOperationType.ARCHIVE_COPY -> 28
        FileOperationType.ARCHIVE_ADD -> 29
        FileOperationType.ARCHIVE_RENAME -> 30
        FileOperationType.ARCHIVE_DELETE -> 31
        FileOperationType.ARCHIVE_MOVE -> 32
        FileOperationType.DOWNLOAD -> 25
        FileOperationType.UPLOAD -> 26
    }

internal fun fileOperationTypeOf(intentId: Int): FileOperationType? = FileOperationType.entries.firstOrNull { it.intentId == intentId }
