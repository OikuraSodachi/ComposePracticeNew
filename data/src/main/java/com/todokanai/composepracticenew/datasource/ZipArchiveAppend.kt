package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ZipArchiveAppend @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun addFiles(
        sources: Set<String>,
        archivePath: String,
        folderNames: List<String>,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        val archive = File(archivePath)
        if (!rewrite.canModify(archivePath)) return@localOperation IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
        rewrite.withLock(archive) { locked -> addLocked(locked, sources, folderNames, ask, askPassword, job, onProgress) }
    }

    private fun addLocked(
        locked: LockedZipArchive,
        sources: Set<String>,
        folderNames: List<String>,
        ask: (WriteConflict) -> ConflictChoice,
        askPassword: ArchivePasswordProvider,
        job: Job,
        onProgress: ProgressListener
    ): IoResult<Unit> {
        val archive = locked.file
        val collected = collectArchiveSources(sources).skippingRefused(::zipRefusalOf)
        if (containsArchive(collected.entries, archive)) return IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself(archive.name))
        if (collected.entries.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress) else IoResult.PartiallyFailed(collected.skipped)
        }
        val checking = IndeterminateProgressReporter(onProgress)
        val passwords = askingPasswordSession(archive.name, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archive.name) } }
        val (plan, infos, password) = rewrite.openOriginal(locked).use { original ->
            val verified = zipPasswordCheckEntryOf(original.fileHeaders)?.let { entry ->
                passwords.verifiedPassword { candidate -> checkZipPassword(original, entry, candidate, passwords.reportChecking) }
            }
            Triple(appendPlanOf(collected.entries, original.fileHeaders, folderNames, archive.name, ask), original.fileHeaders.map(::zipEntryInfoOf), verified)
        }
        if (plan.writes.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
        }
        zipPathTooLongFailureOf(plan.writes.map { zipStoredNameOf(it.target, it.source) })?.let { return it }
        writeAndReplace(locked, plan, infos, password, onProgress).valueOr { return it }
        return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
    }

    private fun containsArchive(entries: List<ArchiveSource>, archive: File): Boolean {
        if (!archive.exists()) return false
        val size = archive.length()
        return entries.any { it is ArchiveSource.Regular && it.bytes == size && Files.isSameFile(it.file.toPath(), archive.toPath()) }
    }

    private fun writeAndReplace(
        locked: LockedZipArchive,
        plan: AppendPlan,
        infos: List<ArchiveEntryInfo>,
        password: String?,
        onProgress: ProgressListener,
    ): IoResult<Unit> {
        val archive = locked.file
        val size = archive.length()
        val files = plan.writes.mapNotNull { it.source as? ArchiveSource.Regular }
        val addedBytes = files.sumOf { it.bytes }
        val copyBytes = if (plan.existingEdits.isEmpty) size else maxEditedZipBytes(size, infos, plan.existingEdits)
        val tracker = ByteProgressTracker(size + addedBytes, files.size + 1, onProgress)
        return rewrite.replaceWithCopy(locked, requiredBytes = copyBytes + addedBytes, tracker) { copy ->
            copyExisting(archive, copy, plan.existingEdits, infos, tracker)
            appendToZip(copy, password) { zos ->
                plan.writes.forEach { writeZipSource(zos, it.target, it.source, password != null, tracker) }
            }
        }
    }

    private fun copyExisting(archive: File, copy: File, edits: ZipEditPlan, infos: List<ArchiveEntryInfo>, tracker: ByteProgressTracker) {
        val size = archive.length()
        tracker.startFile()
        if (edits.isEmpty) {
            archive.inputStream().use { input -> copy.outputStream().use { output -> tracker.pump(input, output, archive.name, size) } }
        } else {
            writeEditedZip(archive, copy, listingIdOf(infos), edits, FailureReason.ArchiveChangedWhileReading(archive.name), tracker)
        }
        tracker.onFileCompleted(archive.name, size)
    }
}
