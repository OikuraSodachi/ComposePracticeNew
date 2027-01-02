package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchivePassword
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
        folderPath: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val operation = AppendOperation(folderPath, resolveConflict, askPassword, coroutineContext.job, onProgress)
        val archive = File(archivePath)
        if (!rewrite.canModify(archivePath)) return@localOperation IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
        rewrite.withLock(archive) { locked -> addLocked(locked, sources, operation) }
    }

    private class AppendOperation(
        val folderPath: ArchiveFolderPath,
        private val resolveConflict: WriteConflictResolver,
        private val askPassword: ArchivePasswordProvider,
        private val job: Job,
        val onProgress: ProgressListener,
    ) {
        fun ask(conflict: WriteConflict): ConflictChoice = runBlocking(job) { resolveConflict.resolve(conflict) }

        fun passwordSessionFor(archiveName: String): ArchivePasswordSession {
            val checking = IndeterminateProgressReporter(onProgress)
            return askingPasswordSession(archiveName, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archiveName) } }
        }
    }

    private class PreparedAppend(val plan: AppendPlan, val infos: List<ArchiveEntryInfo>, val password: ArchivePassword?)

    private fun addLocked(locked: LockedZipArchive, sources: Set<String>, operation: AppendOperation): IoResult<Unit> {
        val archive = locked.file
        val collected = collectArchiveSources(sources).skippingRefused(::zipRefusalOf)
        if (containsArchive(collected.entries, archive)) return IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself(archive.name))
        if (collected.entries.isEmpty()) {
            return if (collected.skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress) else IoResult.PartiallyFailed(collected.skipped)
        }
        val prepared = preparedAppendOf(locked, collected.entries, operation)
        if (prepared.plan.writes.isNotEmpty()) {
            zipPathTooLongFailureOf(prepared.plan.writes.map { zipStoredNameOf(it.target, it.source) })?.let { return it }
            writeAndReplace(locked, prepared, operation.onProgress).valueOr { return it }
        }
        return if (collected.skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(collected.skipped)
    }

    private fun preparedAppendOf(locked: LockedZipArchive, entries: List<ArchiveSource>, operation: AppendOperation): PreparedAppend {
        val archiveName = locked.file.name
        val passwords = operation.passwordSessionFor(archiveName)
        return rewrite.openOriginal(locked).use { original ->
            val password = zipPasswordCheckEntryOf(original.fileHeaders)?.let { entry ->
                passwords.verifiedPassword { candidate -> checkZipPassword(original, entry, candidate, passwords.reportChecking) }
            }
            val plan = appendPlanOf(entries, original.fileHeaders, operation.folderPath, archiveName, operation::ask)
            PreparedAppend(plan, original.fileHeaders.map(::zipEntryInfoOf), password)
        }
    }

    private fun containsArchive(entries: List<ArchiveSource>, archive: File): Boolean {
        if (!archive.exists()) return false
        val size = archive.length()
        return entries.any { it is ArchiveSource.Regular && it.bytes == size && Files.isSameFile(it.file.toPath(), archive.toPath()) }
    }

    private fun writeAndReplace(locked: LockedZipArchive, prepared: PreparedAppend, onProgress: ProgressListener): IoResult<Unit> {
        val plan = prepared.plan
        val archive = locked.file
        val size = archive.length()
        val files = plan.writes.mapNotNull { it.source as? ArchiveSource.Regular }
        val addedBytes = files.sumOf { it.bytes }
        val copyBytes = if (plan.existingEdits.isEmpty) size else maxEditedZipBytes(size, prepared.infos, plan.existingEdits)
        val tracker = ByteProgressTracker(size + addedBytes, files.size + 1, onProgress)
        return rewrite.replaceWithCopy(locked, requiredBytes = copyBytes + addedBytes, tracker) { copy ->
            copyExisting(archive, copy, plan.existingEdits, prepared.infos, tracker)
            appendToZip(copy, prepared.password) { zos ->
                plan.writes.forEach { writeZipSource(zos, it.target, it.source, prepared.password != null, tracker) }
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
