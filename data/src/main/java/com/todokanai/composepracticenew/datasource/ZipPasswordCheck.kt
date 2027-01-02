package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchivePassword
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import java.io.IOException
import java.io.InputStream

internal fun zipEntrySizeOf(header: FileHeader): Long? = header.uncompressedSize.takeIf { it >= 0 }

internal fun zipPasswordCheckEntryOf(headers: List<FileHeader>): FileHeader? =
    passwordCheckEntryOf(headers.filter { zipEntryKindOf(it) == ArchiveEntryKind.FILE && it.isEncrypted }, ::zipEntrySizeOf)

internal fun openZipEntryWith(zf: ZipFile, header: FileHeader, password: ArchivePassword): InputStream? {
    zf.setPassword(password.value.toCharArray())
    return try {
        zf.getInputStream(header)
    } catch (e: ZipException) {
        if (e.type == ZipException.Type.WRONG_PASSWORD) null else throw e
    }
}

internal fun checkZipPassword(zf: ZipFile, header: FileHeader, candidate: ArchivePassword, reportChecking: () -> Unit): PasswordCheck {
    val input = openZipEntryWith(zf, header, candidate) ?: return PasswordCheck.WRONG
    return try {
        input.use { drain(it, reportChecking) }
        PasswordCheck.ACCEPTED
    } catch (e: IOException) {
        PasswordCheck.WRONG_OR_DAMAGED
    }
}

private fun drain(input: InputStream, reportChecking: () -> Unit) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (input.read(buffer) != -1) reportChecking()
}
