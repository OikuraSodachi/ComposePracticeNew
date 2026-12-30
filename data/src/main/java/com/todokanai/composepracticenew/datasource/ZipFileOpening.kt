package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException

internal fun openZipFile(file: File): ZipFile {
    if (!file.exists()) throw NoSuchFileException(file.path)
    if (!file.isFile || file.length() == 0L) throw LocalFailureException(FailureReason.UnreadableArchive(file.name))
    if (!file.canRead()) throw AccessDeniedException(file.path)
    val zf = ZipFile(file).apply { charset = Charsets.UTF_8 }
    try {
        readHeaders(zf, file.name)
    } catch (e: IOException) {
        zf.close()
        throw e
    }
    return zf
}

private fun readHeaders(zf: ZipFile, name: String) {
    try {
        zf.isSplitArchive
    } catch (e: ZipException) {
        throw if (isRejectedContent(e)) LocalFailureException(FailureReason.UnreadableArchive(name), e) else e
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        throw LocalFailureException(FailureReason.UnreadableArchive(name), e)
    }
}

private fun isRejectedContent(e: ZipException): Boolean = e.cause.let { it == null || it is EOFException }
