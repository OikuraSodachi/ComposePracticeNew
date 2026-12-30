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
import net.lingala.zip4j.util.InternalZipConstants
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
    private val ioDispatcher: CoroutineDispatcher,
) {

    @Inject constructor(leftovers: LeftoverDiscarder, @IoDispatcher ioDispatcher: CoroutineDispatcher) : this(File::getFreeSpace, ::forceToDisk, leftovers, ioDispatcher)

    private val archiveLocks = KeyedMutex()

    fun canModify(archivePath: String): Boolean =
        (zipNameRoleOf(File(archivePath).name) as? ArchiveNameRole.Entry)?.set?.layout == VolumeLayout.SELF_LOCATING

    suspend fun <T> withLock(archive: File, block: suspend (LockedZipArchive) -> T): T {
        val lockKey = withContext(ioDispatcher) { archive.canonicalPath }
        return archiveLocks.withLock(lockKey) { block(Held(archive)) }
    }

    fun openOriginal(locked: LockedZipArchive): ZipFile {
        val archive = locked.file
        val zf = openZipFile(archive)
        if (zf.isSplitArchive || zf.fileHeaders.any(::mayMissExtraRecords)) {
            zf.close()
            throw LocalFailureException(FailureReason.ArchiveNotModifiable(archive.name))
        }
        return zf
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
            tracker.reportReadyToCommit()
            replaceFileAtomically(copy, archive)
        }
    }

    private class Held(override val file: File) : LockedZipArchive
}

private fun mayMissExtraRecords(header: FileHeader): Boolean =
    header.extraDataRecords.orEmpty().size >= InternalZipConstants.MAX_EXTRA_DATA_RECORDS_PER_ENTRY

internal inline fun <T> unwrappingZipTask(block: () -> T): T =
    try {
        block()
    } catch (e: ZipException) {
        val cause = e.cause
        if (e.javaClass == ZipException::class.java && (cause is RuntimeException || cause is IOException)) throw cause
        throw e
    }
