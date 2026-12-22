package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod

internal fun zipRefusalOf(source: ArchiveSource): FailureReason? = when (source) {
    is ArchiveSource.Folder -> null
    is ArchiveSource.Regular -> if (isZipFolderName(source.name)) FailureReason.FileNameEndsWithBackslash else null
}

private fun isZipFolderName(name: String): Boolean = name.endsWith('/') || name.endsWith('\\')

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
    require(!isZipFolderName(name)) { "폴더로 저장되는 이름의 파일은 쓰기 전에 걸러야 한다: $name" }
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
