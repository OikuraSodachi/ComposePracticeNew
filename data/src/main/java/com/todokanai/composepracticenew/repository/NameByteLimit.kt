package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

private const val COMMON_MAX_NAME_BYTES = 255

internal fun nameByteLimitViolations(fullName: String): Set<FileNameError> =
    if (fullName.toByteArray(Charsets.UTF_8).size > COMMON_MAX_NAME_BYTES) setOf(FileNameError.TOO_LONG) else emptySet()
