package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class LocalArchiveExtraction @Inject constructor(
    private val extractors: Set<@JvmSuppressWildcards ArchiveExtractor>,
    private val leftovers: LeftoverDiscarder
) {

    suspend fun unzip(
        zipFiles: Set<String>,
        destPath: String,
        layout: ExtractLayout,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        localIo {
            val archive = when (val grouping = groupIntoArchives(zipFiles)) {
                is ArchiveGrouping.Archive -> grouping.archive
                is ArchiveGrouping.NotOneArchive -> throw IllegalArgumentException("아카이브 하나로 묶이는 경로만 받는다: 아카이브 ${grouping.count}개")
                is ArchiveGrouping.Unextractable -> return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(File(grouping.firstPath).name))
            }
            val passwords = passwordSessionOf(File(archive.openPath).name, askPassword, job, IndeterminateProgressReporter(onProgress))
            val size = archive.extractor.measure(archive.openPath, passwords, ExtractionScope.Whole)
            checkDiskSpace(size.knownBytes, File(destPath).freeSpace)?.let { return@localIo IoResult.ItemFailed(it) }
            val tracker = startedTrackerOf(size, onProgress)

            val root = rootOf(File(destPath), archive, layout)
            val slot = if (layout == ExtractLayout.IntoDestination) WriteSlot.Ready(Unit) else mergeDirectoryResolving(root, ask)
            if (slot !is WriteSlot.Ready) {
                tracker.reportComplete()
                return@localIo if (slot == WriteSlot.Link) IoResult.PartiallyFailed(listOf(FailedItem(root.name, FailureReason.UnsupportedLink()))) else IoResult.Done
            }
            val failures = extractInto(root, archive.openPath, archive.extractor, passwords, tracker, ExtractionScope.Whole, ask)
                .map { if (layout == ExtractLayout.IntoDestination) it else it.under(root.name) }
            if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
        }
    }

    suspend fun extractEntries(
        selection: ArchiveEntrySelection,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        localIo {
            val name = File(selection.archivePath).name
            val extractor = extractors.matchOf(name)?.takeIf { it.role is ArchiveNameRole.Entry }?.extractor
                ?: return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(name))
            val passwords = passwordSessionOf(name, askPassword, job, IndeterminateProgressReporter(onProgress))
            val entries = extractor.entries(selection.archivePath, passwords)
            if (listingIdOf(entries) != selection.listing) return@localIo IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed(name))
            val scope = ExtractionScope.Selected(selectedEntryPathsOf(entries, selection.folderNames, selection.keys))
            val dest = File(destPath)
            val size = extractor.measure(selection.archivePath, passwords, scope)
            checkDiskSpace(size.knownBytes, dest.freeSpace)?.let { return@localIo IoResult.ItemFailed(it) }
            val tracker = startedTrackerOf(size, onProgress)
            val failures = extractInto(dest, selection.archivePath, extractor, passwords, tracker, scope, ask)
            if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
        }
    }

    private fun startedTrackerOf(size: ArchiveSize, onProgress: (ProgressPhase) -> Unit): ByteProgressTracker =
        ByteProgressTracker(TransferTotal.of(size.knownBytes, size.unknownSizeCount), size.fileCount, onProgress).also { it.reportStart() }

    private fun extractInto(
        root: File,
        archivePath: String,
        extractor: ArchiveExtractor,
        passwords: ArchivePasswordSession,
        tracker: ByteProgressTracker,
        scope: ExtractionScope,
        ask: (WriteConflict) -> ConflictChoice
    ): List<FailedItem> {
        val writer = ArchiveEntryWriter(ExtractionRoot(root), ask, tracker, leftovers)
        extractor.extract(archivePath, writer, passwords, tracker, scope)
        tracker.reportComplete()
        return writer.failures
    }

    private fun passwordSessionOf(archiveName: String, askPassword: ArchivePasswordProvider, job: Job, checking: IndeterminateProgressReporter) =
        askingPasswordSession(archiveName, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archiveName) } }

    private fun rootOf(dest: File, archive: TargetArchive, layout: ExtractLayout): File = when (layout) {
        ExtractLayout.IntoArchiveFolder -> File(dest, archive.folderName)
        ExtractLayout.IntoDestination -> dest
    }

    fun extractionTargetOf(paths: Set<String>): String? =
        (groupIntoArchives(paths) as? ArchiveGrouping.Archive)?.archive?.openPath

    private fun groupIntoArchives(paths: Collection<String>): ArchiveGrouping {
        val named = paths.map { path -> namedPathOf(path) ?: return ArchiveGrouping.Unextractable(path) }
        val entrySets = named.filter { it.role is ArchiveNameRole.Entry }.mapTo(HashSet()) { it.setKey }
        named.firstOrNull { it.role is ArchiveNameRole.LaterVolume && it.setKey !in entrySets }?.let { return ArchiveGrouping.Unextractable(it.path) }
        val archives = named.filter { it.role is ArchiveNameRole.Entry }.map { TargetArchive(it.path, it.extractor, it.role.set.folderName) }
        return archives.singleOrNull()?.let(ArchiveGrouping::Archive) ?: ArchiveGrouping.NotOneArchive(archives.size)
    }

    private fun namedPathOf(path: String): NamedPath? =
        extractors.matchOf(File(path).name)?.let { NamedPath(path, it.extractor, it.role) }

    private data class NamedPath(val path: String, val extractor: ArchiveExtractor, val role: ArchiveNameRole) {
        val setKey: Triple<ArchiveExtractor, String?, String> get() = Triple(extractor, File(path).parent, role.set.id)
    }

    private data class TargetArchive(val openPath: String, val extractor: ArchiveExtractor, val folderName: String)

    private sealed interface ArchiveGrouping {

        data class Archive(val archive: TargetArchive) : ArchiveGrouping

        data class NotOneArchive(val count: Int) : ArchiveGrouping

        data class Unextractable(val firstPath: String) : ArchiveGrouping
    }
}
