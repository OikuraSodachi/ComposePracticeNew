package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ZipArchiveEdit @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun rename(target: ArchiveEntryTarget, newName: String, onNameTaken: OnNameTaken, onProgress: ProgressListener): IoResult<Unit> =
        edit(target.archivePath, target.listing, onProgress) { entries, archiveName ->
            zipRenamePlanOf(entries, target.folderPath, target.key, newName, onNameTaken, archiveName)
        }

    suspend fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>, onProgress: ProgressListener): IoResult<Unit> =
        edit(selection.archivePath, selection.listing, onProgress) { entries, _ ->
            IoResult.Success(zipDeletePlanOf(entries.map { it.info }, selection.folderPath, selection.keys))
        }

    suspend fun move(
        selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>,
        destination: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        onProgress: ProgressListener,
    ): IoResult<Unit> {
        val job = currentCoroutineContext().job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        return edit(selection.archivePath, selection.listing, onProgress) { entries, archiveName ->
            zipMovePlanOf(entries, selection.folderPath, selection.keys, destination, archiveName, ask)
        }
    }

    private suspend fun edit(
        archivePath: String,
        listing: ArchiveListingId,
        onProgress: ProgressListener,
        planOf: (entries: List<ZipRenameEntry>, archiveName: String) -> IoResult<ZipEditPlan>,
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val archive = File(archivePath)
        if (!rewrite.canModify(archivePath)) return@localOperation IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
        rewrite.withLock(archive) { locked -> editLocked(locked, listing, onProgress, planOf) }
    }

    private fun editLocked(
        locked: LockedZipArchive,
        listing: ArchiveListingId,
        onProgress: ProgressListener,
        planOf: (entries: List<ZipRenameEntry>, archiveName: String) -> IoResult<ZipEditPlan>,
    ): IoResult<Unit> {
        val archive = locked.file
        val entries = rewrite.openOriginal(locked).use { zf ->
            zf.fileHeaders.map { ZipRenameEntry(zipEntryInfoOf(it), it.isFileNameUTF8Encoded) }
        }
        val changedReason = FailureReason.ArchiveChangedSinceViewed(archive.name)
        if (listingIdOf(entries.map { it.info }) != listing) return IoResult.ItemFailed(changedReason)
        val plan = planOf(entries, archive.name).valueOr { return it }
        if (plan.isEmpty) return IoResult.Done
        val size = archive.length()
        val tracker = ByteProgressTracker(size, totalFileCount = 1, onProgress)
        return rewrite.replaceWithCopy(locked, requiredBytes = maxEditedZipBytes(size, entries.map { it.info }, plan), tracker) { copy ->
            tracker.startFile()
            writeEditedZip(archive, copy, listing, plan, changedReason, tracker)
            tracker.onFileCompleted(archive.name, size)
        }
    }
}
