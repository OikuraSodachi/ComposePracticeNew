package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.ProgressListener
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import javax.inject.Inject

class LocalEntryMutator internal constructor(
    private val ioDispatcher: CoroutineDispatcher,
    private val removeEntry: (File) -> Boolean
) {

    @Inject constructor(@IoDispatcher ioDispatcher: CoroutineDispatcher) : this(ioDispatcher, File::delete)

    suspend fun rename(targetFile: String, newName: String, overwrite: Boolean): IoResult<Unit> = finishingOnIo(ioDispatcher) {
        val source = File(targetFile)
        localIo { renameEntry(source, newName, overwrite) }
    }

    private suspend fun renameEntry(source: File, newName: String, overwrite: Boolean): IoResult<Unit> {
        val dest = File(source.parentFile, newName)
        if (source.entryKind != LocalEntryKind.LINK && dest.entryKind != LocalEntryKind.LINK && isSameEntry(source, dest)) {
            Files.move(source.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return IoResult.Done
        }
        if (!dest.exists()) {
            Files.move(source.toPath(), dest.toPath())
            return IoResult.Done
        }
        if (!overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))
        return when (val action = mergeActionOf(source.entryKind.mergeKind, dest.entryKind.mergeKind)) {
            MergeAction.MergeInto -> mergeDirectory(source, dest)
            MergeAction.Replace -> {
                replaceFileAtomically(source, dest)
                IoResult.Done
            }
            is MergeAction.Blocked -> IoResult.ItemFailed(action.reasonAt(newName))
        }
    }

    private suspend fun mergeDirectory(source: File, dest: File): IoResult<Unit> {
        findMergeBlocker(source, dest)?.let { reason -> return IoResult.ItemFailed(reason) }
        return when (val merged = mergeInto(source, dest)) {
            is IoResult.PartiallyFailed -> IoResult.PartiallyFailed(merged.failures.map { it.under(source.name) })
            else -> merged
        }
    }

    private fun findMergeBlocker(source: File, dest: File): FailureReason? =
        source.localTreeTopDown().firstNotNullOfOrNull { entry ->
            val counterpart = dest.toPath().resolve(source.toPath().relativize(entry.file.toPath()))
            val counterpartKind = counterpart.toFile().entryKind.takeIf { Files.exists(counterpart, LinkOption.NOFOLLOW_LINKS) }
            val location = mergeLocationOf(source, dest, entry.file)
            val blocked = mergeActionInMergedFolderOf(entry.kind.entryKind.mergeKind, counterpartKind?.mergeKind) as? MergeAction.Blocked
            when {
                entry.kind == LocalTreeEntryKind.UNLISTED_DIRECTORY && counterpartKind == LocalEntryKind.DIRECTORY -> FailureReason.FolderUnreadable(location)
                else -> blocked?.reasonAt(location)
            }
        }

    private fun mergeLocationOf(source: File, dest: File, file: File): String =
        source.slashRelativePathOf(file).let { relative -> if (relative.isEmpty()) dest.name else "${dest.name}/$relative" }

    private suspend fun mergeInto(source: File, dest: File): IoResult<Unit> {
        val children = source.listFiles() ?: return IoResult.ItemFailed(FailureReason.FolderUnreadable())
        forEachCollectingFailures(children.toList(), nameOf = { it.name }) { child ->
            localIo { mergeEntry(child, File(dest, child.name)) }
        }.valueOr { return it }
        return if (source.delete()) IoResult.Done
               else IoResult.ItemFailed(FailureReason.MergedSourceNotRemoved(source.name))
    }

    private suspend fun mergeEntry(child: File, target: File): IoResult<Unit> = when {
        !target.exists() -> { Files.move(child.toPath(), target.toPath()); IoResult.Done }
        child.entryKind == LocalEntryKind.DIRECTORY -> mergeInto(child, target)
        else -> { replaceFileAtomically(child, target); IoResult.Done }
    }

    private fun isSameEntry(a: File, b: File): Boolean =
        try {
            Files.isSameFile(a.toPath(), b.toPath())
        } catch (e: NoSuchFileException) {
            false
        }

    suspend fun delete(targetFiles: Set<String>, onProgress: ProgressListener): IoResult<Unit> = finishingOnIo(ioDispatcher) {
        onProgress(ProgressPhase.Starting)
        val trees = targetFiles.map { File(it).let { root -> root to root.localTreeBottomUp().map { entry -> entry.file }.toList() } }
        val progress = LocalDeletionProgress(trees.sumOf { (_, files) -> files.size }, onProgress)
        forEachCollectingFailures(trees, nameOf = { (root, _) -> root.name }) { (root, files) ->
            deleteTree(root, files, progress)
        }
    }

    private suspend fun deleteTree(root: File, leafFirstFiles: List<File>, progress: LocalDeletionProgress): IoResult<Unit> =
        forEachCollectingFailures(
            leafFirstFiles,
            nameOf = { root.slashRelativePathOf(it) },
            isBlockedBy = { file, failed -> file.isAncestorOf(failed) },
            onBlocked = { progress.passOver(it.name) }
        ) { file ->
            val deleted = deleteEntry(file)
            progress.afterDeleting(file.name)
            if (deleted) IoResult.Done else IoResult.ItemFailed(null)
        }

    private fun deleteEntry(file: File): Boolean = removeEntry(file) || Files.notExists(file.toPath(), LinkOption.NOFOLLOW_LINKS)

    private fun File.isAncestorOf(entry: File): Boolean = entry.toPath() != toPath() && entry.toPath().startsWith(toPath())

    suspend fun makeDirectory(parentPath: String, name: String): IoResult<Unit> = finishingOnIo(ioDispatcher) {
        localIo {
            Files.createDirectory(File(parentPath, name).toPath())
            IoResult.Done
        }
    }
}

private class LocalDeletionProgress(total: Int, private val onProgress: ProgressListener) {
    private val total = total.coerceAtLeast(1)

    private var processed = 0
    private var passedOver = 0

    fun afterDeleting(name: String) {
        processed++
        report(name)
    }

    fun passOver(name: String) {
        processed++
        passedOver++
        report(name)
    }

    private fun report(name: String) = onProgress.afterItem(ProgressPhase.Counted(processed, passedOver, total, name))
}

private val LocalEntryKind.mergeKind: MergeEntryKind
    get() = when (this) {
        LocalEntryKind.DIRECTORY -> MergeEntryKind.FOLDER
        LocalEntryKind.LINK -> MergeEntryKind.LINK
        LocalEntryKind.FILE -> MergeEntryKind.FILE
    }
