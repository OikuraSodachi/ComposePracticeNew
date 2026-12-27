package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.WriteConflict
import java.io.File
import java.io.OutputStream
import java.nio.file.Files

class ArchiveEntryWriter(
    private val root: ExtractionRoot,
    private val ask: (WriteConflict) -> ConflictChoice,
    private val tracker: ByteProgressTracker,
    private val leftovers: LeftoverDiscarder,
    private val ensureActive: () -> Unit,
) {

    val failures: List<FailedItem>
        get() = failureList

    private val failureList = mutableListOf<FailedItem>()

    private val skippedFolders = mutableSetOf<File>()

    fun createFolder(entryName: String) {
        ensureActive()
        folderCreated(entryName)
    }

    fun createFolderWithoutContent(entryName: String) {
        ensureActive()
        if (folderCreated(entryName)) failureList += FailedItem(entryName, FailureReason.ArchiveFolderEntryHasContent)
    }

    fun openFile(entryName: String, fileBytes: Long?): OutputStream? {
        ensureActive()
        return openOrSkip(entryName) ?: null.also { passOver(entryName, fileBytes) }
    }

    fun skipLink(entryName: String, fileBytes: Long?) {
        ensureActive()
        failureList += FailedItem(entryName, FailureReason.UnsupportedLink())
        passOver(entryName, fileBytes)
    }

    private fun openOrSkip(entryName: String): OutputStream? {
        val target = targetOrSkip(entryName) ?: return null
        val parent = target.parentFile ?: return null
        if (!folderReady(parent)) return null
        return when (val slot = openNewFileResolving(target, ask)) {
            is WriteSlot.Ready -> slot.value
            WriteSlot.Skipped -> null
            WriteSlot.Link -> null.also { failureList += linkFailureAt(target) }
        }
    }

    fun discardFile(entryName: String) {
        root.targetOf(entryName)?.let(leftovers::discardReporting)
    }

    private fun folderCreated(entryName: String): Boolean = targetOrSkip(entryName)?.let(::folderReady) == true

    private fun folderReady(dir: File): Boolean {
        if (skippedFolders.any { dir.startsWith(it) }) return false
        return foldersFromRootTo(dir).all(::createdFolder)
    }

    private fun createdFolder(folder: File): Boolean {
        if (folder.entryKind == LocalEntryKind.DIRECTORY) return true
        return when (mergeDirectoryResolving(folder, ask)) {
            is WriteSlot.Ready -> true
            WriteSlot.Skipped -> false.also { skippedFolders += folder }
            WriteSlot.Link -> false.also { skippedFolders += folder; failureList += linkFailureAt(folder) }
        }
    }

    private fun linkFailureAt(target: File): FailedItem = FailedItem(root.directory.slashRelativePathOf(target), FailureReason.UnsupportedLink())

    private fun foldersFromRootTo(dir: File): List<File> =
        generateSequence(dir) { if (it == root.directory) null else it.parentFile }.toList().asReversed()

    private fun targetOrSkip(entryName: String): File? =
        root.targetOf(entryName) ?: null.also { failureList += FailedItem(entryName, FailureReason.UnsafeArchiveEntryPath) }

    private fun passOver(entryName: String, fileBytes: Long?) {
        tracker.skipFiles(1)
        fileBytes?.let { tracker.passOverBytes(it, entryName) }
    }
}

internal fun createDirectories(dir: File) {
    Files.createDirectories(dir.toPath())
}
