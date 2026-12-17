package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.ZipFile
import java.io.File
import java.io.IOException
import java.nio.file.NoSuchFileException

internal fun openZipFile(file: File): ZipFile {
    if (!file.exists()) throw NoSuchFileException(file.path)
    if (!file.isFile || file.length() == 0L) throw LocalFailureException(FailureReason.UnreadableArchive(file.name))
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
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        throw LocalFailureException(FailureReason.UnreadableArchive(name), e)
    }
}
