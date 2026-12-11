package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

/** ext4·FAT 등 주요 파일시스템의 파일 이름 길이 한도(UTF-8 바이트). */
internal const val COMMON_MAX_NAME_BYTES = 255

internal fun nameByteLimitViolations(fullName: String, maxBytes: Int = COMMON_MAX_NAME_BYTES): Set<FileNameError> =
    if (fullName.toByteArray(Charsets.UTF_8).size > maxBytes) setOf(FileNameError.TOO_LONG) else emptySet()
