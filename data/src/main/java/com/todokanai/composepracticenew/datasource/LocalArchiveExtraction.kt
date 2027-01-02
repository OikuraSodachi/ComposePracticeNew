package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.inject.Inject

class LocalArchiveExtraction internal constructor(
    private val extractors: Set<@JvmSuppressWildcards ArchiveExtractor>,
    private val freeSpaceOf: (File) -> Long,
    private val leftovers: LeftoverDiscarder,
    private val ioDispatcher: CoroutineDispatcher
) {

    @Inject constructor(
        extractors: Set<@JvmSuppressWildcards ArchiveExtractor>,
        leftovers: LeftoverDiscarder,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(extractors, LocalFileChecks::freeSpaceOf, leftovers, ioDispatcher)

    suspend fun unzip(
        openPath: String,
        destPath: String,
        layout: ExtractLayout,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val job = coroutineContext.job
        val ask = blockingAskOf(resolveConflict, job)
        val archive = targetArchiveOf(openPath)
            ?: return@localOperation IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(File(openPath).name))
        val passwords = passwordSessionOf(File(archive.openPath).name, askPassword, job, IndeterminateProgressReporter(onProgress))
        val size = archive.extractor.measure(archive.openPath, passwords, ExtractionScope.Whole)
        checkDiskSpace(size.knownBytes, freeSpaceOf(File(destPath)))?.let { return@localOperation IoResult.ItemFailed(it) }
        val tracker = startedTrackerOf(size, onProgress)

        val placement = placementOf(File(destPath), archive.folderName, layout)
        when (placement.claimRoot(ask)) {
            is WriteSlot.Ready -> Unit
            WriteSlot.Skipped -> return@localOperation IoResult.Done.also { tracker.reportComplete() }
            WriteSlot.Link -> return@localOperation IoResult.PartiallyFailed(listOf(FailedItem(placement.root.name, FailureReason.UnsupportedLink()))).also { tracker.reportComplete() }
        }
        val failures = extractInto(placement.root, archive.openPath, archive.extractor, passwords, tracker, ExtractionScope.Whole, ask, job::ensureActive)
            .map(placement.toDestinationRelative)
        if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
    }

    suspend fun extractEntries(
        selection: ArchiveEntrySelection<ArchiveEntryKey>,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val job = coroutineContext.job
        val ask = blockingAskOf(resolveConflict, job)
        val name = File(selection.archivePath).name
        val extractor = extractors.matchOf(name)?.takeIf { it.role is ArchiveNameRole.Entry }?.extractor
            ?: return@localOperation IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(name))
        val passwords = passwordSessionOf(name, askPassword, job, IndeterminateProgressReporter(onProgress))
        val entries = extractor.entries(selection.archivePath, passwords)
        if (listingIdOf(entries) != selection.listing) return@localOperation IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed(name))
        val scope = ExtractionScope.Selected(selectedEntryPathsOf(entries, selection.folderPath, selection.keys))
        val dest = File(destPath)
        val size = extractor.measure(selection.archivePath, passwords, scope)
        checkDiskSpace(size.knownBytes, freeSpaceOf(dest))?.let { return@localOperation IoResult.ItemFailed(it) }
        val tracker = startedTrackerOf(size, onProgress)
        val failures = extractInto(dest, selection.archivePath, extractor, passwords, tracker, scope, ask, job::ensureActive)
        if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
    }

    private fun startedTrackerOf(size: ArchiveSize, onProgress: ProgressListener): ByteProgressTracker =
        ByteProgressTracker(TransferTotal.of(size.knownBytes, size.unknownSizeCount), size.fileCount, onProgress).also { it.reportStart() }

    private fun extractInto(
        root: File,
        archivePath: String,
        extractor: ArchiveExtractor,
        passwords: ArchivePasswordSession,
        tracker: ByteProgressTracker,
        scope: ExtractionScope,
        ask: (WriteConflict) -> ConflictChoice,
        ensureActive: () -> Unit
    ): List<FailedItem> {
        val writer = ArchiveEntryWriter(ExtractionRoot(root), ask, tracker, leftovers, ensureActive)
        extractor.extract(archivePath, writer, passwords, tracker, scope)
        tracker.reportComplete()
        return writer.failures
    }

    private fun blockingAskOf(resolveConflict: WriteConflictResolver, job: Job): (WriteConflict) -> ConflictChoice =
        { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }

    private fun passwordSessionOf(archiveName: String, askPassword: ArchivePasswordProvider, job: Job, checking: IndeterminateProgressReporter) =
        askingPasswordSession(archiveName, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archiveName) } }

    private fun placementOf(dest: File, folderName: String, layout: ExtractLayout): ExtractionPlacement = when (layout) {
        ExtractLayout.IntoArchiveFolder -> {
            val folder = File(dest, folderName)
            ExtractionPlacement(
                root = folder,
                claimRoot = { ask -> mergeDirectoryResolving(folder, ask) },
                toDestinationRelative = { it.under(folderName) }
            )
        }
        ExtractLayout.IntoDestination -> ExtractionPlacement(
            root = dest,
            claimRoot = { WriteSlot.Ready(Unit) },
            toDestinationRelative = { it }
        )
    }

    fun extractionTargetOf(paths: Set<String>): String? {
        val named = paths.map { namedPathOf(it) ?: return null }
        val entries = named.filter { it.role is ArchiveNameRole.Entry }
        val entrySets = entries.mapTo(HashSet()) { it.setKey }
        if (named.any { it.setKey !in entrySets }) return null
        return entries.singleOrNull()?.path
    }

    private fun targetArchiveOf(openPath: String): TargetArchive? =
        namedPathOf(openPath)?.takeIf { it.role is ArchiveNameRole.Entry }?.let { TargetArchive(it.path, it.extractor, it.role.set.folderName) }

    private fun namedPathOf(path: String): NamedPath? =
        extractors.matchOf(File(path).name)?.let { NamedPath(path, it.extractor, it.role) }

    private data class NamedPath(val path: String, val extractor: ArchiveExtractor, val role: ArchiveNameRole) {
        val setKey: Triple<ArchiveExtractor, String?, String> get() = Triple(extractor, File(path).parent, role.set.id)
    }

    private class ExtractionPlacement(
        val root: File,
        val claimRoot: (ask: (WriteConflict) -> ConflictChoice) -> WriteSlot<Unit>,
        val toDestinationRelative: (FailedItem) -> FailedItem
    )

    private data class TargetArchive(val openPath: String, val extractor: ArchiveExtractor, val folderName: String)
}
