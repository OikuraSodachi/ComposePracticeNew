package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.FileHeader
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

class ZipArchiveExtractor @Inject constructor() : ArchiveExtractor {

    override fun nameRoleOf(fileName: String): ArchiveNameRole? = zipNameRoleOf(fileName)

    override fun measure(path: String, passwords: ArchivePasswordSession, scope: ExtractionScope): ArchiveSize =
        openZip(path).use { zf ->
            val files = scopedHeadersOf(zf, scope).map { it.header }.filter { !it.isDirectory }
            val knownSizes = files.mapNotNull(::zipEntrySizeOf)
            ArchiveSize(knownBytes = knownBytesSumOf(knownSizes, File(path).name),fileCount = files.size, unknownSizeCount = files.size - knownSizes.size)
        }

    override fun entries(path: String, passwords: ArchivePasswordSession): List<ArchiveEntryInfo> =
        openZip(path).use { zf -> zipHeadersOf(zf).map(::zipEntryInfoOf) }

    override fun extract(path: String, writer: ArchiveEntryWriter, passwords: ArchivePasswordSession, tracker: ByteProgressTracker, scope: ExtractionScope) {
        openZip(path).use { zf ->
            val scoped = scopedHeadersOf(zf, scope)
            val checkEntry = zipPasswordCheckEntryOf(scoped.map { it.header })
            scoped.forEach { (header, entryPath) ->
                if (header.isDirectory) {
                    writer.createFolder(entryPath)
                    return@forEach
                }
                if (isZipLinkEntry(header)) {
                    writer.skipLink(entryPath, zipEntrySizeOf(header))
                    return@forEach
                }
                openEntry(zf, header, checkEntry, passwords).use { input ->
                    val output = writer.openFile(entryPath, zipEntrySizeOf(header)) ?: return@forEach
                    tracker.startFile()
                    try {
                        output.use { tracker.pump(input, it, entryPath, zipEntrySizeOf(header)) }
                    } catch (e: CancellationException) {
                        writer.discardFile(entryPath)
                        throw e
                    }
                }
                tracker.onFileCompleted(entryPath, zipEntrySizeOf(header))
            }
        }
    }

    private fun scopedHeadersOf(zf: ZipFile, scope: ExtractionScope): List<ScopedHeader> =
        zipHeadersOf(zf).mapIndexedNotNull { index, header -> scope.pathOf(index, header.fileName)?.let { ScopedHeader(header, it) } }

    private data class ScopedHeader(val header: FileHeader, val entryPath: String)

    private fun openZip(path: String): ZipFile {
        val file = File(path)
        if (zipNameRoleOf(file.name)?.set?.layout == VolumeLayout.NUMBERED) {
            numberedVolumesOf(file)
            return openZipFile(file)
        }
        val zf = openZipFile(file)
        try {
            checkSplitVolumes(zf, file.name)
        } catch (e: IOException) {
            zf.close()
            throw e
        }
        return zf
    }

    private fun checkSplitVolumes(zf: ZipFile, name: String) {
        if (!zf.isSplitArchive) return
        zf.splitZipFiles.firstOrNull { !it.isFile }?.let { throw MissingArchiveVolumeException(name, it.name) }
    }

    private fun openEntry(zf: ZipFile, header: FileHeader, checkEntry: FileHeader?, passwords: ArchivePasswordSession): InputStream {
        if (!header.isEncrypted) return zf.getInputStream(header)
        val password = passwords.verifiedPassword { candidate -> checkZipPassword(zf, checkNotNull(checkEntry), candidate, passwords.reportChecking) }
        return openZipEntryWith(zf, header, password) ?: throw LocalFailureException(FailureReason.ArchiveEntryPasswordMismatch(header.fileName))
    }

}

internal fun isZipSymlink(externalAttributes: ByteArray?): Boolean {
    if (externalAttributes == null || externalAttributes.size < 4) return false
    val unixMode = ((externalAttributes[3].toInt() and 0xFF) shl 8) or (externalAttributes[2].toInt() and 0xFF)
    return isSymlinkMode(unixMode)
}

internal fun zipHeadersOf(zf: ZipFile): List<FileHeader> =
    zf.fileHeaders.also { headers ->
        if (headers.any { UNDECODABLE_MARK in it.fileName }) throw LocalFailureException(FailureReason.ArchiveEntryNameUnreadable)
    }

internal fun zipEntryInfoOf(header: FileHeader): ArchiveEntryInfo = ArchiveEntryInfo(
    path = header.fileName,
    kind = when {
        header.isDirectory -> ArchiveEntryKind.FOLDER
        isZipLinkEntry(header) -> ArchiveEntryKind.LINK
        else -> ArchiveEntryKind.FILE
    },
    sizeBytes = zipEntrySizeOf(header),
    lastModifiedMillis = header.lastModifiedTimeEpoch,
    isEncrypted = header.isEncrypted,
)

private const val UNDECODABLE_MARK = '�'
