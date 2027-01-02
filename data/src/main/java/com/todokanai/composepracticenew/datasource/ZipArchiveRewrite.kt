package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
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
    private val ioDispatcher: CoroutineDispatcher,
) {

    @Inject constructor(leftovers: LeftoverDiscarder, @IoDispatcher ioDispatcher: CoroutineDispatcher) : this(LocalFileChecks::freeSpaceOf, ::forceToDisk, leftovers, ioDispatcher)

    private val archiveLocks = KeyedMutex()

    fun canModify(archivePath: String): Boolean =
        (zipNameRoleOf(File(archivePath).name) as? ArchiveNameRole.Entry)?.set?.layout == VolumeLayout.SELF_LOCATING

    suspend fun <T> modify(archivePath: String, block: suspend (LockedZipArchive) -> IoResult<T>): IoResult<T> {
        val archive = File(archivePath)
        if (!canModify(archivePath)) return IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
        return withLock(archive, block)
    }

    private suspend fun <T> withLock(archive: File, block: suspend (LockedZipArchive) -> T): T {
        val lockKey = withContext(ioDispatcher) { archive.canonicalPath }
        return archiveLocks.withLock(lockKey) { block(Held(archive)) }
    }

    fun openOriginal(locked: LockedZipArchive): ZipFile {
        val archive = locked.file
        return openZipFile(archive).closingUnlessCompleted { zf ->
            if (zf.isSplitArchive || hasUnreadExtraData(archive)) throw LocalFailureException(FailureReason.ArchiveNotModifiable(archive.name))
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
            requireReopenable(copy, FailureReason.ArchiveNotModifiable(archive.name))
            syncToDisk(copy)
            tracker.reportReadyToCommit()
            replaceFileAtomically(copy, archive)
        }
    }

    private class Held(override val file: File) : LockedZipArchive
}

private fun hasUnreadExtraData(archive: File): Boolean =
    RandomAccessFile(archive, "r").use { readZipModel(it).centralDirectory.fileHeaders.any(::hasUnreadExtraData) }

private fun hasUnreadExtraData(header: FileHeader): Boolean =
    header.extraFieldLength >= EXTRA_RECORD_HEADER_BYTES &&
        header.extraDataRecords.orEmpty().sumOf { EXTRA_RECORD_HEADER_BYTES + it.sizeOfData } != header.extraFieldLength

private const val EXTRA_RECORD_HEADER_BYTES = 4

internal inline fun <T> unwrappingZipTask(block: () -> T): T =
    try {
        block()
    } catch (e: ZipException) {
        val cause = e.cause
        if (e.javaClass == ZipException::class.java && (cause is RuntimeException || cause is IOException)) throw cause
        throw e
    }
