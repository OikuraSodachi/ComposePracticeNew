package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileSystemRefusal
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Files

internal fun refusingDeletionOf(vararg locked: File): (File) -> Unit = { file ->
    if (file in locked) throw AccessDeniedException(file.path)
    Files.deleteIfExists(file.toPath())
}

internal fun deletionRefusedAt(file: File) = FailureReason.FileSystemRefused(file.path, FileSystemRefusal.AccessDenied)
