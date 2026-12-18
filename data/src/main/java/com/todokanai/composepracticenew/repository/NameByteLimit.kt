package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

internal const val COMMON_MAX_NAME_BYTES = 255

internal fun nameByteLimitViolations(fullName: String, maxBytes: Int = COMMON_MAX_NAME_BYTES): Set<FileNameError> =
    if (fullName.toByteArray(Charsets.UTF_8).size > maxBytes) setOf(FileNameError.TOO_LONG) else emptySet()
