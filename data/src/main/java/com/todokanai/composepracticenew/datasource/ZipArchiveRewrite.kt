package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LockedZipArchive {
    val file: File
}

@Singleton
class ZipArchiveRewrite internal constructor(
    private val freeSpaceOf: (File) -> Long,
    private val syncToDisk: (File) -> Unit,
    private val leftovers: LeftoverDiscarder,
) {

    @Inject constructor(leftovers: LeftoverDiscarder) : this(File::getFreeSpace, ::forceToDisk, leftovers)

    private val archiveLocks = KeyedMutex<String>()

    fun canModify(archivePath: String): Boolean =
        (zipNameRoleOf(File(archivePath).name) as? ArchiveNameRole.Entry)?.set?.layout == VolumeLayout.SELF_LOCATING

    suspend fun <T> withLock(archive: File, block: suspend (LockedZipArchive) -> T): T = archiveLocks.withLock(archive.canonicalPath) { block(Held(archive)) }

    fun openOriginal(locked: LockedZipArchive): ZipFile {
        val archive = locked.file
        val zf = openZipFile(archive)
        if (zf.isSplitArchive) {
            zf.close()
            throw LocalFailureException(FailureReason.ArchiveNotModifiable(archive.name))
        }
        return zf
    }

    fun rewrite(
        locked: LockedZipArchive,
        archiveSizeMultiple: Int,
        addedBytes: Long,
        addedFiles: Int,
        newEntryPassword: String?,
        onProgress: (ProgressPhase) -> Unit,
        edit: (ZipFile, ByteProgressTracker) -> Unit,
    ): IoResult<Unit> {
        val archive = locked.file
        val tracker = ByteProgressTracker(archive.length() + addedBytes, addedFiles + 1, onProgress)
        return replaceWithCopy(locked, archive.length() * archiveSizeMultiple + addedBytes, tracker) { copy ->
            copyWithProgress(archive, copy, tracker)
            ZipFile(copy, newEntryPassword?.toCharArray()).use { zf ->
                zf.charset = Charsets.UTF_8
                edit(zf, tracker)
            }
        }
    }

    fun replaceWithCopy(locked: LockedZipArchive, requiredBytes: Long, tracker: ByteProgressTracker, writeCopy: (File) -> Unit): IoResult<Unit> {
        val archive = locked.file
        val dir = archive.absoluteFile.parentFile
        checkDiskSpace(requiredBytes, freeSpaceOf(dir))?.let { return IoResult.ItemFailed(it) }
        tracker.reportStart()
        val copy = File.createTempFile(".${archive.name}.", ".tmp", dir)
        return leftovers.deletingUnlessCompleted(copy) {
            writeCopy(copy)
            syncToDisk(copy)
            tracker.reportComplete()
            replaceFileAtomically(copy, archive)
        }
    }

    private class Held(override val file: File) : LockedZipArchive

    private fun copyWithProgress(archive: File, copy: File, tracker: ByteProgressTracker) {
        val size = archive.length()
        tracker.startFile()
        archive.inputStream().use { input -> copy.outputStream().use { output -> tracker.pump(input, output, archive.name, size) } }
        tracker.onFileCompleted(archive.name, size)
    }
}

internal inline fun <T> unwrappingZipTask(block: () -> T): T =
    try {
        block()
    } catch (e: ZipException) {
        val cause = e.cause
        if (e.javaClass == ZipException::class.java && (cause is RuntimeException || cause is IOException)) throw cause
        throw e
    }
