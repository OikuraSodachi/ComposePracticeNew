package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.ProgressListener
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import java.io.IOException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import javax.inject.Inject

class LocalEntryMutator internal constructor(
    private val ioDispatcher: CoroutineDispatcher,
    private val removeEntry: (File) -> Unit
) {

    @Inject constructor(@IoDispatcher ioDispatcher: CoroutineDispatcher) : this(ioDispatcher, { Files.deleteIfExists(it.toPath()) })

    suspend fun rename(targetFile: String, newName: String, onNameTaken: OnNameTaken): IoResult<Unit> = finishingOnIo(ioDispatcher) {
        val source = File(targetFile)
        localIo { renameEntry(source, newName, onNameTaken) }
    }

    private suspend fun renameEntry(source: File, newName: String, onNameTaken: OnNameTaken): IoResult<Unit> {
        val dest = File(source.parentFile, newName)
        if (source.entryKind != LocalEntryKind.LINK && dest.entryKind != LocalEntryKind.LINK && isSameEntry(source, dest)) {
            Files.move(source.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return IoResult.Done
        }
        if (!dest.exists()) {
            Files.move(source.toPath(), dest.toPath())
            return IoResult.Done
        }
        when (onNameTaken) {
            OnNameTaken.FAIL -> return IoResult.ItemFailed(FailureReason.NameTaken(newName))
            OnNameTaken.OVERWRITE -> Unit
        }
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
            val kind = entry.kind
            when {
                kind is LocalTreeEntryKind.UnlistedDirectory && counterpartKind == LocalEntryKind.DIRECTORY -> kind.reason(location)
                else -> blocked?.reasonAt(location)
            }
        }

    private fun mergeLocationOf(source: File, dest: File, file: File): String =
        source.slashRelativePathOf(file).let { relative -> if (relative.isEmpty()) dest.name else "${dest.name}/$relative" }

    private suspend fun mergeInto(source: File, dest: File): IoResult<Unit> {
        forEachCollectingFailures(childFilesOrFailure(source), nameOf = { it.name }) { child ->
            localIo { mergeEntry(child, File(dest, child.name)) }
        }.valueOr { return it }
        return localIo(describe = { FailureReason.MergedSourceNotRemoved(source.name, ioFailureReasonOf(it)) }) {
            removeEntry(source)
            IoResult.Done
        }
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
        val trees = targetFiles.map { File(it).let { root -> root to root.localTreeBottomUp().toList() } }
        val progress = LocalDeletionProgress(trees.sumOf { (_, entries) -> entries.size }, onProgress)
        forEachCollectingFailures(trees, nameOf = { (root, _) -> root.name }) { (root, entries) ->
            deleteTree(root, entries, progress)
        }
    }

    private suspend fun deleteTree(root: File, leafFirstEntries: List<LocalTreeEntry>, progress: LocalDeletionProgress): IoResult<Unit> =
        forEachCollectingFailures(
            leafFirstEntries,
            nameOf = { root.slashRelativePathOf(it.file) },
            isBlockedBy = { entry, failed -> entry.file.isAncestorOf(failed.file) },
            onBlocked = { progress.passOver(it.file.name) }
        ) { entry ->
            localIo(describe = { deletionFailureReasonOf(entry.kind, it) }) {
                removeEntry(entry.file)
                IoResult.Done
            }.also { progress.afterDeleting(entry.file.name) }
        }

    private fun deletionFailureReasonOf(kind: LocalTreeEntryKind, e: IOException): FailureReason? =
        if (kind is LocalTreeEntryKind.UnlistedDirectory && e is DirectoryNotEmptyException) kind.reason() else ioFailureReasonOf(e)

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
