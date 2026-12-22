package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

internal fun writeZipSource(zos: ZipOutputStream, name: String, source: ArchiveSource, encrypt: Boolean, tracker: ByteProgressTracker) {
    when (source) {
        is ArchiveSource.Folder -> writeFolder(zos, name)
        is ArchiveSource.Regular -> writeFile(zos, name, source, encrypt, tracker)
    }
}

private fun writeFolder(zos: ZipOutputStream, name: String) {
    zos.putNextEntry(ZipParameters().apply { fileNameInZip = "$name/" })
    zos.closeEntry()
}

private fun writeFile(zos: ZipOutputStream, name: String, source: ArchiveSource.Regular, encrypt: Boolean, tracker: ByteProgressTracker) {
    tracker.startFile()
    zos.putNextEntry(fileParameters(name, encrypt))
    source.file.inputStream().use { input ->
        tracker.pump(input, zos, source.file.name, source.bytes)
    }
    zos.closeEntry()
    tracker.onFileCompleted(source.file.name, source.bytes)
}

private fun fileParameters(name: String, encrypt: Boolean): ZipParameters = ZipParameters().apply {
    fileNameInZip = name
    if (encrypt) {
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
    }
}
