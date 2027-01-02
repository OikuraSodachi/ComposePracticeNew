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
    return ZipFile(file).apply { charset = Charsets.UTF_8 }.closingUnlessCompleted { readHeaders(it, file) }
}

internal inline fun ZipFile.closingUnlessCompleted(block: (ZipFile) -> Unit): ZipFile {
    var completed = false
    try {
        block(this)
        completed = true
    } finally {
        if (!completed) close()
    }
    return this
}

internal fun requireReopenable(written: File, refusal: FailureReason) {
    try {
        openZipFile(written).close()
    } catch (e: LocalFailureException) {
        throw LocalFailureException(refusal, e)
    }
}

private fun readHeaders(zf: ZipFile, file: File) {
    try {
        readZipModel(file)
        zf.isSplitArchive
    } catch (e: IOException) {
        throw rejectionReasonOf(e, file.name)?.let { LocalFailureException(it, e) } ?: e
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        throw LocalFailureException(FailureReason.UnreadableArchive(file.name), e)
    }
}

private fun rejectionReasonOf(e: IOException, name: String): FailureReason? = when {
    e is EOFException -> FailureReason.UnreadableArchive(name)
    e !is ZipException -> null
    e.type == ZipException.Type.UNKNOWN_COMPRESSION_METHOD -> FailureReason.UnsupportedArchiveCompression(name)
    e.cause == null || e.cause is EOFException -> FailureReason.UnreadableArchive(name)
    else -> null
}
