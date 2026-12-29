package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.ProgressMark
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.failedItemsAt
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import javax.inject.Inject

class LocalTreeTransfer internal constructor(
    private val isSamePartition: (File, File) -> Boolean,
    private val freeSpaceOf: (File) -> Long,
    private val syncToDisk: (File) -> Unit,
    private val leftovers: LeftoverDiscarder,
    private val ioDispatcher: CoroutineDispatcher
) {

    @Inject constructor(leftovers: LeftoverDiscarder, @IoDispatcher ioDispatcher: CoroutineDispatcher) :
        this(LocalFileChecks::isSamePartition, File::getFreeSpace, ::forceToDisk, leftovers, ioDispatcher)

    suspend fun copy(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit> = localOperation(ioDispatcher) copy@{
        val roots = targetFiles.map(::File)
        val totals = treeTotalsOf(roots)
        val totalBytes = roots.sumOf { totals.of(it).bytes }
        checkDiskSpace(totalBytes, freeSpaceOf(File(targetPath)))?.let { return@copy IoResult.ItemFailed(it) }
        val progress = TreeProgress(ByteProgressTracker(totalBytes, roots.sumOf { totals.of(it).fileCount }, onProgress), totals)
        progress.reportStart()

        forEachCollectingFailures(roots, nameOf = { it.name }) { root ->
            transferRoot(root) { failures -> copyEntry(root, File(targetPath, root.name), progress, resolveConflict, deleteSource = false, failures) }
        }.also { progress.reportComplete() }
    }

    suspend fun move(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit> = localOperation(ioDispatcher) move@{
        val roots = targetFiles.map(::File)
        val destDir = File(targetPath)

        val totals = treeTotalsOf(roots)
        val samePartition = roots.map { isSamePartition(it, destDir) }

        val crossBytes = roots.indices
            .filter { !samePartition[it] }
            .sumOf { totals.of(roots[it]).bytes }
        if (crossBytes > 0) {
            val free = freeSpaceOf(destDir)
            if (free == 0L) return@move IoResult.ItemFailed(FailureReason.NoFreeSpace)
            checkDiskSpace(crossBytes, free)?.let { return@move IoResult.ItemFailed(it) }
        }
        val progress = TreeProgress(ByteProgressTracker(roots.sumOf { totals.of(it).bytes }, roots.sumOf { totals.of(it).fileCount }, onProgress), totals)
        progress.reportStart()

        forEachCollectingFailures(roots.zip(samePartition), nameOf = { (root, _) -> root.name }) { (root, samePartitionAsDest) ->
            val dest = File(targetPath, root.name)
            transferRoot(root) { failures ->
                if (samePartitionAsDest) renameEntry(root, dest, progress, resolveConflict, failures)
                else copyEntry(root, dest, progress, resolveConflict, deleteSource = true, failures)
            }
        }.also { progress.reportComplete() }
    }

    private inline fun transferRoot(root: File, transfer: (MutableList<EntryFailure>) -> Unit): IoResult<Unit> {
        val failures = mutableListOf<EntryFailure>()
        transfer(failures)
        return if (failures.isEmpty()) IoResult.Done
        else IoResult.PartiallyFailed(failures.flatMap { it.failure.failedItemsAt(root.slashRelativePathOf(it.file)) })
    }

    private inline fun attempting(src: File, progress: TreeProgress, failures: MutableList<EntryFailure>, step: () -> Boolean): Boolean {
        val mark = progress.mark()
        return localIo { IoResult.Success(step()) }.valueOr { failure ->
            failures += EntryFailure(src, failure)
            progress.passOverRest(src, mark)
            return false
        }
    }

    private suspend fun copyEntry(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        deleteSource: Boolean,
        failures: MutableList<EntryFailure>
    ): Boolean {
        currentCoroutineContext().ensureActive()
        return attempting(src, progress, failures) { copyEntryOrThrow(src, target, progress, resolveConflict, deleteSource, failures) }
    }

    private suspend fun copyEntryOrThrow(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        deleteSource: Boolean,
        failures: MutableList<EntryFailure>
    ): Boolean {
        when (src.entryKind) {
            LocalEntryKind.LINK -> return false.also { failures += unsupportedLink(src) }
            LocalEntryKind.DIRECTORY -> {
                when (val slot = createDirectoryResolving(target) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> Unit
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
                }
                if (deleteSource) syncToDisk(target.parentFile!!)
                val complete = childrenOf(src).fold(true) { complete, child ->
                    copyEntry(child, File(target, child.name), progress, resolveConflict, deleteSource, failures) && complete
                }
                if (complete && deleteSource) Files.delete(src.toPath())
                return complete
            }
            LocalEntryKind.FILE -> Unit
        }
        src.inputStream().use { input ->
            val output = when (val slot = openNewFileResolving(target) { resolveConflict.resolve(it) }) {
                is WriteSlot.Ready -> slot.value
                WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
            }
            progress.startFile()
            leftovers.deletingOnCancel(target) {
                output.use { progress.pump(input, it, src) }
            }
        }
        if (deleteSource) persistCopy(target)
        progress.onFileCompleted(src)
        if (deleteSource) Files.delete(src.toPath())
        return true
    }

    private fun persistCopy(copy: File) {
        syncToDisk(copy)
        syncToDisk(copy.parentFile!!)
    }

    private suspend fun renameEntry(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        failures: MutableList<EntryFailure>
    ): Boolean {
        currentCoroutineContext().ensureActive()
        return attempting(src, progress, failures) { renameEntryOrThrow(src, target, progress, resolveConflict, failures) }
    }

    private suspend fun renameEntryOrThrow(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        failures: MutableList<EntryFailure>
    ): Boolean {
        val kind = src.entryKind
        if (kind == LocalEntryKind.LINK) return false.also { failures += unsupportedLink(src) }
        if (kind == LocalEntryKind.DIRECTORY) {
            try {
                Files.move(src.toPath(), target.toPath())
                progress.passOver(src)
                return true
            } catch (e: FileAlreadyExistsException) {
                when (val slot = resolveExisting(target, sourceIsDirectory = true) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> Unit
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
                }
            }
            val complete = childrenOf(src).fold(true) { complete, child ->
                renameEntry(child, File(target, child.name), progress, resolveConflict, failures) && complete
            }
            if (complete) Files.delete(src.toPath())
            return complete
        }
        when (val slot = reserveFileResolving(target) { resolveConflict.resolve(it) }) {
            is WriteSlot.Ready -> try {
                replaceFileAtomically(src, target)
            } catch (e: IOException) {
                if (slot.value != FileReservation.CREATED) throw e
                return abandonedReservation(src, target, e, progress, failures)
            }
            WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
        }
        progress.passOver(src)
        return true
    }

    private fun abandonedReservation(src: File, reservation: File, error: IOException, progress: TreeProgress, failures: MutableList<EntryFailure>): Boolean {
        failures += EntryFailure(src, leftovers.discardInto(reservation, IoResult.ItemFailed(ioFailureReasonOf(error))))
        progress.passOver(src)
        return false
    }

    private fun passedOver(src: File, slot: WriteSlot<*>, progress: TreeProgress, failures: MutableList<EntryFailure>): Boolean {
        progress.passOver(src)
        if (slot == WriteSlot.Link) failures += unsupportedLink(src)
        return false
    }

    private fun unsupportedLink(src: File) = EntryFailure(src, IoResult.ItemFailed(FailureReason.UnsupportedLink()))

    private fun childrenOf(dir: File): List<File> = dir.listFiles()?.toList() ?: throw LocalFailureException(FailureReason.FolderUnreadable())

    private fun treeTotalsOf(roots: List<File>): TreeTotals {
        val byEntry = HashMap<File, TreeTotal>()
        for (root in roots) for (entry in root.localTreeTopDown()) {
            when (entry.kind) {
                LocalTreeEntryKind.LINK -> Unit
                LocalTreeEntryKind.DIRECTORY, LocalTreeEntryKind.UNLISTED_DIRECTORY -> byEntry[entry.file] = TreeTotal.NONE
                LocalTreeEntryKind.FILE -> {
                    val file = TreeTotal(1, entry.file.length())
                    byEntry[entry.file] = file
                    generateSequence(entry.file) { if (it == root) null else it.parentFile }.drop(1)
                        .forEach { dir -> byEntry[dir] = byEntry.getValue(dir) + file }
                }
            }
        }
        return TreeTotals(byEntry)
    }

    private class TreeTotal(val fileCount: Int, val bytes: Long) {
        operator fun plus(other: TreeTotal) = TreeTotal(fileCount + other.fileCount, bytes + other.bytes)

        companion object {
            val NONE = TreeTotal(0, 0L)
        }
    }

    private class TreeTotals(private val byEntry: Map<File, TreeTotal>) {
        fun of(entry: File): TreeTotal = byEntry[entry] ?: TreeTotal.NONE
    }

    private class TreeProgress(private val tracker: ByteProgressTracker, private val totals: TreeTotals) {
        fun reportStart() = tracker.reportStart()

        fun reportComplete() = tracker.reportComplete()

        fun mark(): ProgressMark = tracker.mark()

        fun startFile() = tracker.startFile()

        fun pump(input: InputStream, output: OutputStream, src: File) = tracker.pump(input, output, src.name, src.length())

        fun onFileCompleted(src: File) = tracker.onFileCompleted(src.name, src.length())

        fun passOver(src: File) = passOverRest(src, tracker.mark())

        fun passOverRest(src: File, mark: ProgressMark) {
            val total = totals.of(src)
            tracker.catchUp(mark, total.fileCount, total.bytes, src.name)
        }
    }
}

private class EntryFailure(val file: File, val failure: IoResult.Failure)
