package com.todokanai.composepracticenew.datasource

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException
import java.nio.file.NoSuchFileException

internal object LocalFileChecks {

    fun isSamePartition(a: File, b: File): Boolean =
        try {
            Os.stat(a.canonicalPath).st_dev == Os.stat(b.canonicalPath).st_dev
        } catch (e: ErrnoException) {
            false
        } catch (e: IOException) {
            false
        }

    fun freeSpaceOf(directory: File): Long =
        try {
            Os.statvfs(directory.path).let { it.f_bfree * it.f_frsize }
        } catch (e: ErrnoException) {
            throw fileSystemExceptionOf(e, directory.path)
        }

    fun checkDiskSpace(needed: Long, free: Long): FailureReason? =
        if (free < needed) FailureReason.NotEnoughSpace(needed, free) else null

    private fun fileSystemExceptionOf(e: ErrnoException, path: String): FileSystemException = when (e.errno) {
        OsConstants.ENOENT -> NoSuchFileException(path)
        OsConstants.EACCES -> AccessDeniedException(path)
        else -> FileSystemException(path, null, Os.strerror(e.errno))
    }.apply { initCause(e) }
}
