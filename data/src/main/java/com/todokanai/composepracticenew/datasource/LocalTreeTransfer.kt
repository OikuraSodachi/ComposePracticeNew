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
        this(LocalFileChecks::isSamePartition, LocalFileChecks::freeSpaceOf, ::forceToDisk, leftovers, ioDispatcher)

    suspend fun copy(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit> = localOperation(ioDispatcher) copy@{
        val roots = targetFiles.map(::File)
        val totals = treeTotalsOf(roots)
        val totalBytes = roots.sumOf { totals.of(it).bytes }
        checkDiskSpace(totalBytes, freeSpaceOf(File(targetPath)))?.let { return@copy IoResult.ItemFailed(it) }
        val progress = TreeProgress(ByteProgressTracker(totalBytes, roots.sumOf { totals.of(it).fileCount }, onProgress), totals)
        progress.reportStart()

        forEachCollectingFailures(roots, nameOf = { it.name }) { root ->
            transferRoot(root, progress, resolveConflict) { copy(root, File(targetPath, root.name)) }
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
            transferRoot(root, progress, resolveConflict) {
                if (samePartitionAsDest) rename(root, dest) else moveByCopy(root, dest)
            }
        }.also { progress.reportComplete() }
    }

    private inline fun transferRoot(
        root: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        transfer: RootTransfer.() -> Unit
    ): IoResult<Unit> {
        val failures = RootTransfer(progress, resolveConflict).apply(transfer).failures
        return if (failures.isEmpty()) IoResult.Done
        else IoResult.PartiallyFailed(failures.flatMap { it.failure.failedItemsAt(root.slashRelativePathOf(it.file)) })
    }

    private inner class RootTransfer(private val progress: TreeProgress, private val resolveConflict: WriteConflictResolver) {

        val failures = mutableListOf<EntryFailure>()

        suspend fun copy(src: File, target: File): Boolean =
            transferring(src, directory = { copyDirectory(src, target) }, file = { copyFile(src, target) })

        private suspend fun copyDirectory(src: File, target: File): Boolean {
            if (!makeDirectory(src, target)) return false
            return allChildren(src) { copy(it, File(target, it.name)) }
        }

        private suspend fun copyFile(src: File, target: File): Boolean {
            if (!writeFile(src, target)) return false
            progress.onFileCompleted(src)
            return true
        }

        suspend fun moveByCopy(src: File, target: File): Boolean =
            transferring(src, directory = { moveDirectoryByCopy(src, target) }, file = { moveFileByCopy(src, target) })

        private suspend fun moveDirectoryByCopy(src: File, target: File): Boolean {
            if (!makeDirectory(src, target)) return false
            syncToDisk(target.parentFile!!)
            val complete = allChildren(src) { moveByCopy(it, File(target, it.name)) }
            if (complete) Files.delete(src.toPath())
            return complete
        }

        private suspend fun moveFileByCopy(src: File, target: File): Boolean {
            if (!writeFile(src, target)) return false
            persistCopy(target)
            progress.onFileCompleted(src)
            Files.delete(src.toPath())
            return true
        }

        suspend fun rename(src: File, target: File): Boolean =
            transferring(src, directory = { renameDirectory(src, target) }, file = { renameFile(src, target) })

        private suspend fun renameDirectory(src: File, target: File): Boolean {
            try {
                Files.move(src.toPath(), target.toPath())
                progress.passOver(src)
                return true
            } catch (e: FileAlreadyExistsException) {
                when (val slot = resolveExisting(target, sourceIsDirectory = true) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> Unit
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot)
                }
            }
            val complete = allChildren(src) { rename(it, File(target, it.name)) }
            if (complete) Files.delete(src.toPath())
            return complete
        }

        private suspend fun renameFile(src: File, target: File): Boolean {
            when (val slot = reserveFileResolving(target) { resolveConflict.resolve(it) }) {
                is WriteSlot.Ready -> try {
                    replaceFileAtomically(src, target)
                } catch (e: IOException) {
                    if (slot.value != FileReservation.CREATED) throw e
                    return abandonedReservation(src, target, e)
                }
                WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot)
            }
            progress.passOver(src)
            return true
        }

        private suspend fun makeDirectory(src: File, target: File): Boolean =
            when (val slot = createDirectoryResolving(target) { resolveConflict.resolve(it) }) {
                is WriteSlot.Ready -> true
                WriteSlot.Skipped, WriteSlot.Link -> passedOver(src, slot)
            }

        private suspend fun writeFile(src: File, target: File): Boolean {
            src.inputStream().use { input ->
                val output = when (val slot = openNewFileResolving(target) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> slot.value
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot)
                }
                progress.startFile()
                leftovers.deletingOnCancel(target) {
                    output.use { progress.pump(input, it, src) }
                }
            }
            return true
        }

        private suspend inline fun transferring(src: File, directory: () -> Boolean, file: () -> Boolean): Boolean {
            currentCoroutineContext().ensureActive()
            return attempting(src) {
                when (src.entryKind) {
                    LocalEntryKind.LINK -> refusedLink(src)
                    LocalEntryKind.DIRECTORY -> directory()
                    LocalEntryKind.FILE -> file()
                }
            }
        }

        private inline fun allChildren(dir: File, transfer: (File) -> Boolean): Boolean =
            childFilesOrFailure(dir).fold(true) { complete, child -> transfer(child) && complete }

        private inline fun attempting(src: File, step: () -> Boolean): Boolean {
            val mark = progress.mark()
            return localIo { IoResult.Success(step()) }.valueOr { failure ->
                failures += EntryFailure(src, failure)
                progress.passOverRest(src, mark)
                return false
            }
        }

        private fun abandonedReservation(src: File, reservation: File, error: IOException): Boolean {
            failures += EntryFailure(src, leftovers.discardInto(reservation, IoResult.ItemFailed(ioFailureReasonOf(error))))
            progress.passOver(src)
            return false
        }

        private fun passedOver(src: File, slot: WriteSlot<*>): Boolean {
            progress.passOver(src)
            return if (slot == WriteSlot.Link) refusedLink(src) else false
        }

        private fun refusedLink(src: File): Boolean {
            failures += EntryFailure(src, IoResult.ItemFailed(FailureReason.UnsupportedLink()))
            return false
        }
    }

    private fun persistCopy(copy: File) {
        syncToDisk(copy)
        syncToDisk(copy.parentFile!!)
    }

    private fun treeTotalsOf(roots: List<File>): TreeTotals {
        val byEntry = HashMap<File, TreeTotal>()
        for (root in roots) for (entry in root.localTreeTopDown()) {
            when (entry.kind) {
                LocalTreeEntryKind.Link -> Unit
                LocalTreeEntryKind.Directory, is LocalTreeEntryKind.UnlistedDirectory -> byEntry[entry.file] = TreeTotal.NONE
                LocalTreeEntryKind.RegularFile -> {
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
