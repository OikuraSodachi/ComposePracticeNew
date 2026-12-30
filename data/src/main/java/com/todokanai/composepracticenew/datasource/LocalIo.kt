package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.model.IoResult
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException

internal inline fun <T> localIo(describe: (IOException) -> FailureReason? = ::ioFailureReasonOf, block: () -> IoResult<T>): IoResult<T> =
    try {
        block()
    } catch (e: LocalFailureException) {
        IoResult.ItemFailed(e.reason)
    } catch (e: IOException) {
        IoResult.ItemFailed(describe(e))
    }

internal open class LocalFailureException(val reason: FailureReason, cause: Throwable? = null) : IOException(reason.toString(), cause)

internal fun ioFailureReasonOf(e: IOException): FailureReason? = when {
    e is LocalFailureException -> e.reason
    e is FileSystemException -> FailureReason.FileSystemRefused(targetOf(e), e.reason?.let(FileSystemRefusal::Reported) ?: missingReasonOf(e))
    else -> e.message?.let(FailureReason::IoFailed)
}

private fun targetOf(e: FileSystemException): String? = e.otherFile?.let { "${e.file.orEmpty()} -> $it" } ?: e.file

private fun missingReasonOf(e: FileSystemException): FileSystemRefusal = when (e) {
    is FileAlreadyExistsException -> FileSystemRefusal.AlreadyExists
    is AccessDeniedException -> FileSystemRefusal.AccessDenied
    is NoSuchFileException -> FileSystemRefusal.NotFound
    is DirectoryNotEmptyException -> FileSystemRefusal.NotEmpty
    is NotDirectoryException -> FileSystemRefusal.NotFolder
    else -> FileSystemRefusal.Other(e.javaClass.simpleName)
}
