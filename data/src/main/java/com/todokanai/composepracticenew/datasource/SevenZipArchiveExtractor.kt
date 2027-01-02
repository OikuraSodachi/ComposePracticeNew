package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.SevenZipNativeInitializationException
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Date

class SevenZipArchiveExtractor(
    private val names: (String) -> ArchiveNameRole?,
    private val formats: List<ArchiveFormat>,
    private val errorFlagsMeanIncompleteListing: Boolean,
) : ArchiveExtractor {

    override fun nameRoleOf(fileName: String): ArchiveNameRole? = names(fileName)

    override fun measure(path: String, passwords: ArchivePasswordSession, scope: ExtractionScope): ArchiveSize =
        withArchive(path, passwords) { archive, _ ->
            val files = (0 until archive.numberOfItems).filter { i ->
                val kind = entryKindOf(archive, i)
                !kind.archiveKind.isFolder && scope.pathOf(i, kind.path) != null
            }
            val knownSizes = files.mapNotNull { knownBytesOf(archive, it) }
            ArchiveSize(knownBytesSumOf(knownSizes, File(path).name), files.size, files.size - knownSizes.size)
        }

    override fun entries(path: String, passwords: ArchivePasswordSession): List<ArchiveEntryInfo> =
        withArchive(path, passwords) { archive, _ -> (0 until archive.numberOfItems).map { entryInfoOf(archive, it) } }

    override fun extract(path: String, writer: ArchiveEntryWriter, passwords: ArchivePasswordSession, tracker: ByteProgressTracker, scope: ExtractionScope) {
        withArchive(path, passwords) { archive, input ->
            verifyPassword(archive, input, scope, passwords)
            SevenZipExtractCallback({ scopedEntryOf(archive, it, scope) }, { entryKindOf(archive, it).path }, { knownBytesOf(archive, it) }, { passwords.verified }, writer, tracker).use { callback ->
                runCollectingFailure(callback) { archive.extract(indicesOf(scope), false, callback) }
            }
        }
    }

    private fun verifyPassword(archive: IInArchive, input: SevenZipInput, scope: ExtractionScope, passwords: ArchivePasswordSession) {
        val index = passwordCheckIndexOf(archive, scope) ?: return
        passwords.verifiedPassword { candidate ->
            input.checkingPassword { checkPassword(archive, index, candidate, passwords.reportChecking) }
        }
    }

    private fun indicesOf(scope: ExtractionScope): IntArray? = when (scope) {
        ExtractionScope.Whole -> null
        is ExtractionScope.Selected -> scope.indices
    }

    private fun scopedEntryOf(archive: IInArchive, index: Int, scope: ExtractionScope): SevenZipEntryKind {
        val kind = entryKindOf(archive, index)
        return kind.at(checkNotNull(scope.pathOf(index, kind.path)) { "범위 밖의 항목($index)을 풀겠다고 알렸다" })
    }

    private fun <T> withArchive(path: String, passwords: ArchivePasswordSession, block: (IInArchive, SevenZipInput) -> T): T {
        loadSevenZip()
        val file = File(path)
        return inputOf(file).use { input ->
            openArchive(input, passwords, file.name).use { archive ->
                checkListingComplete(archive, input, file.name)
                try {
                    block(archive, input)
                } catch (e: IOException) {
                    throw input.readFailure ?: e
                }
            }
        }
    }

    private fun inputOf(file: File): SevenZipInput = when (names(file.name)?.set?.layout) {
        VolumeLayout.NUMBERED -> SevenZipInput.Numbered(numberedVolumesOf(file))
        VolumeLayout.SELF_LOCATING, null -> SevenZipInput.SelfLocating(file)
    }

    private fun openArchive(input: SevenZipInput, passwords: ArchivePasswordSession, name: String): IInArchive {
        for (format in formats) openAs(format, input, passwords)?.let { return it }
        input.missingVolume?.let { throw MissingArchiveVolumeException(name, it) }
        throw LocalFailureException(FailureReason.UnreadableArchive(name))
    }

    private fun checkListingComplete(archive: IInArchive, input: SevenZipInput, name: String) {
        incompleteListingFailureOf(
            archiveName = name,
            missingVolume = input.missingVolume,
            error = archive.getArchiveProperty(PropID.ERROR),
            errorFlags = archive.getArchiveProperty(PropID.ERROR_FLAGS) as Int?,
            errorFlagsMeanIncompleteListing = errorFlagsMeanIncompleteListing,
            suppliedVolumes = input.suppliedVolumeCount,
            readVolumes = archive.getArchiveProperty(PropID.NUM_VOLUMES) as Int?,
        )?.let { throw it }
    }

    private fun openAs(format: ArchiveFormat, input: SevenZipInput, passwords: ArchivePasswordSession): IInArchive? {
        val first = SevenZipOpenCallback(passwords.verified, input)
        try {
            return SevenZip.openInArchive(format, input.stream(), first)
        } catch (e: SevenZipException) {
            input.readFailure?.let { throw it }
            if (!first.passwordRequested) return null
        }
        val password = passwords.verifiedPassword { candidate ->
            input.checkingPassword {
                try {
                    SevenZip.openInArchive(format, input.stream(), SevenZipOpenCallback(candidate, input)).close()
                    PasswordCheck.ACCEPTED
                } catch (e: SevenZipException) {
                    PasswordCheck.WRONG_OR_DAMAGED
                }
            }
        }
        return input.reportingReadFailure { SevenZip.openInArchive(format, input.stream(), SevenZipOpenCallback(password, input)) }
    }

    private fun passwordCheckIndexOf(archive: IInArchive, scope: ExtractionScope): Int? =
        passwordCheckEntryOf(
            (0 until archive.numberOfItems).filter { isEncryptedFileIn(archive, it, scope) },
        ) { knownBytesOf(archive, it) }

    private fun isEncryptedFileIn(archive: IInArchive, index: Int, scope: ExtractionScope): Boolean {
        val kind = entryKindOf(archive, index)
        return kind is SevenZipEntryKind.File && scope.pathOf(index, kind.path) != null && archive.getProperty(index, PropID.ENCRYPTED) == true
    }

    private fun checkPassword(archive: IInArchive, index: Int, candidate: ArchivePassword, reportChecking: () -> Unit): PasswordCheck {
        val callback = SevenZipPasswordCheckCallback(candidate, reportChecking)
        runCollectingFailure(callback) { archive.extract(intArrayOf(index), false, callback) }
        return checkNotNull(callback.result) { "비밀번호 확인 추출이 항목 결과 없이 끝났다" }
    }

    private fun runCollectingFailure(callback: FailureRecordingCallback, extract: () -> Unit) {
        try {
            extract()
        } catch (e: SevenZipException) {
            throw callback.failure ?: e
        }
        callback.failure?.let { throw it }
    }

    companion object {
        fun rar(): SevenZipArchiveExtractor = SevenZipArchiveExtractor(::rarNameRoleOf, listOf(ArchiveFormat.RAR, ArchiveFormat.RAR5), errorFlagsMeanIncompleteListing = true)

        fun sevenZip(): SevenZipArchiveExtractor = SevenZipArchiveExtractor(::sevenZipNameRoleOf, listOf(ArchiveFormat.SEVEN_ZIP), errorFlagsMeanIncompleteListing = false)

        fun iso(): SevenZipArchiveExtractor = SevenZipArchiveExtractor({ singleFileRoleOf(it, ".iso") }, listOf(ArchiveFormat.UDF, ArchiveFormat.ISO), errorFlagsMeanIncompleteListing = false)
    }
}

internal class SevenZipExtractCallback(
    private val entryOf: (Int) -> SevenZipEntryKind,
    private val skippedPathOf: (Int) -> String,
    private val sizeOf: (Int) -> Long?,
    private val verifiedPassword: () -> ArchivePassword?,
    private val writer: ArchiveEntryWriter,
    private val tracker: ByteProgressTracker,
) : IArchiveExtractCallback, ICryptoGetTextPassword, FailureRecordingCallback, Closeable {

    private val recorder = FailureRecorder()

    override val failure: Throwable? get() = recorder.failure

    override fun cryptoGetTextPassword(): String = recorder.record {
        verifiedPassword()?.value ?: throw LocalFailureException(FailureReason.ArchivePasswordUnverifiable)
    }

    private var currentOutputStream: OutputStream? = null
    private var currentPath = ""
    private var currentItemBytes: Long? = null

    override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? = recorder.record {
        if (extractAskMode != ExtractAskMode.EXTRACT) {
            currentPath = skippedPathOf(index)
            currentItemBytes = null
            return@record null
        }
        val entry = entryOf(index)
        currentPath = entry.path
        when (entry) {
            is SevenZipEntryKind.Folder -> { currentItemBytes = null; writer.createFolder(entry.path); null }
            is SevenZipEntryKind.FolderWithContent -> { currentItemBytes = null; writer.createFolderWithoutContent(entry.path); null }
            is SevenZipEntryKind.File -> openFile(entry.path, sizeOf(index))
            is SevenZipEntryKind.Link -> { currentItemBytes = null; writer.skipLink(entry.path, sizeOf(index)); null }
        }
    }

    override fun prepareOperation(extractAskMode: ExtractAskMode) {}

    override fun setOperationResult(extractOperationResult: ExtractOperationResult) = recorder.record {
        val output = currentOutputStream
        currentOutputStream = null
        output?.close()
        if (extractOperationResult != ExtractOperationResult.OK) throw LocalFailureException(FailureReason.UnreadableArchiveEntry(currentPath, extractOperationResult.name))
        if (output != null) tracker.onFileCompleted(currentPath, currentItemBytes)
    }

    override fun setTotal(total: Long) {}
    override fun setCompleted(complete: Long) = recorder.record {
        val isLastFileDone = currentOutputStream == null && !tracker.hasFilesLeft
        if (!isLastFileDone) tracker.reportCurrent(currentPath, currentItemBytes)
    }

    override fun close() {
        val output = currentOutputStream ?: return
        currentOutputStream = null
        output.close()
        if (failure is CancellationException) writer.discardFile(currentPath)
    }

    private fun openFile(path: String, size: Long?): ISequentialOutStream? {
        currentItemBytes = size
        val output = writer.openFile(path, size) ?: return null
        currentOutputStream = output
        tracker.startFile()
        return ISequentialOutStream { data ->
            recorder.record {
                output.write(data)
                tracker.addBytes(data.size.toLong(), path, size)
                data.size
            }
        }
    }
}

internal fun loadSevenZip(initialize: () -> Unit = SevenZip::initSevenZipFromPlatformJAR) {
    try {
        initialize()
    } catch (e: SevenZipNativeInitializationException) {
        throw LocalFailureException(FailureReason.ArchiveLibraryUnavailable, e)
    }
}

internal fun incompleteListingFailureOf(
    archiveName: String,
    missingVolume: String?,
    error: Any?,
    errorFlags: Int?,
    errorFlagsMeanIncompleteListing: Boolean,
    suppliedVolumes: Int,
    readVolumes: Int?,
): LocalFailureException? = when {
    missingVolume != null && error != null -> MissingArchiveVolumeException(archiveName, missingVolume)
    errorFlagsMeanIncompleteListing && errorFlags != null && errorFlags != 0 -> LocalFailureException(FailureReason.UnreadableArchive(archiveName))
    readVolumes != null && readVolumes < suppliedVolumes -> LocalFailureException(FailureReason.UnreadableArchive(archiveName))
    else -> null
}

private fun knownBytesOf(archive: IInArchive, index: Int): Long? = (archive.getProperty(index, PropID.SIZE) as? Long)?.takeIf { it >= 0 }

private fun entryInfoOf(archive: IInArchive, index: Int): ArchiveEntryInfo {
    val kind = entryKindOf(archive, index)
    return ArchiveEntryInfo(
        path = kind.path,
        kind = kind.archiveKind,
        sizeBytes = knownBytesOf(archive, index),
        lastModifiedMillis = (archive.getProperty(index, PropID.LAST_MODIFICATION_TIME) as? Date)?.time,
        isEncrypted = archive.getProperty(index, PropID.ENCRYPTED) == true,
    )
}

private fun entryKindOf(archive: IInArchive, index: Int): SevenZipEntryKind =
    sevenZipEntryKindOf(
        isFolder = archive.getProperty(index, PropID.IS_FOLDER),
        path = archive.getProperty(index, PropID.PATH),
        isLink = isLinkEntry(archive, index),
        hasContent = hasSevenZipContent(size = archive.getProperty(index, PropID.SIZE), packedSize = archive.getProperty(index, PropID.PACKED_SIZE)),
    )

private fun isLinkEntry(archive: IInArchive, index: Int): Boolean =
    isSevenZipLink(
        symLink = archive.getProperty(index, PropID.SYM_LINK),
        hardLink = archive.getProperty(index, PropID.HARD_LINK),
        posixAttrib = archive.getProperty(index, PropID.POSIX_ATTRIB),
        attributes = archive.getProperty(index, PropID.ATTRIBUTES),
    )

internal fun sevenZipEntryKindOf(isFolder: Any?, path: Any?, isLink: Boolean, hasContent: Boolean): SevenZipEntryKind {
    if (path !is String) throw LocalFailureException(FailureReason.ArchiveEntryNameUnreadable)
    val normalized = path.replace('\\', '/')
    return when {
        isLink -> SevenZipEntryKind.Link(normalized)
        isFolder as? Boolean == true -> if (hasContent) SevenZipEntryKind.FolderWithContent(normalized) else SevenZipEntryKind.Folder(normalized)
        else -> SevenZipEntryKind.File(normalized)
    }
}

internal fun hasSevenZipContent(size: Any?, packedSize: Any?): Boolean =
    packedSize is Long && packedSize != 0L && size != 0L

internal fun isSevenZipLink(symLink: Any?, hardLink: Any?, posixAttrib: Any?, attributes: Any?): Boolean =
    isLinkTarget(symLink) || isLinkTarget(hardLink) ||
        (posixAttrib as? Int)?.let(::isSymlinkMode) == true ||
        (attributes as? Int)?.let(::isUnixExtendedSymlink) == true

private fun isLinkTarget(target: Any?): Boolean = (target as? String)?.isNotEmpty() == true

private fun isUnixExtendedSymlink(attributes: Int): Boolean =
    (attributes and FILE_ATTRIBUTE_UNIX_EXTENSION) != 0 && isSymlinkMode(attributes ushr 16)

private const val FILE_ATTRIBUTE_UNIX_EXTENSION = 0x8000

internal sealed interface SevenZipEntryKind {

    val path: String

    data class Folder(override val path: String) : SevenZipEntryKind

    data class FolderWithContent(override val path: String) : SevenZipEntryKind

    data class File(override val path: String) : SevenZipEntryKind

    data class Link(override val path: String) : SevenZipEntryKind

    val archiveKind: ArchiveEntryKind
        get() = when (this) {
            is Folder -> ArchiveEntryKind.FOLDER
            is FolderWithContent -> ArchiveEntryKind.FOLDER_WITH_CONTENT
            is File -> ArchiveEntryKind.FILE
            is Link -> ArchiveEntryKind.LINK
        }

    fun at(path: String): SevenZipEntryKind = when (this) {
        is Folder -> copy(path = path)
        is FolderWithContent -> copy(path = path)
        is File -> copy(path = path)
        is Link -> copy(path = path)
    }
}
