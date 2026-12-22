package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File

internal class CollectedArchiveSources(val entries: List<ArchiveSource>, val skipped: List<FailedItem>) {

    fun skippingRefused(refusalOf: (ArchiveSource) -> FailureReason?): CollectedArchiveSources {
        val refused = entries.mapNotNull { entry -> refusalOf(entry)?.let { FailedItem(entry.name, it) } }
        return CollectedArchiveSources(entries.filter { refusalOf(it) == null }, skipped + refused)
    }
}

internal fun collectArchiveSources(targetFiles: Collection<String>): CollectedArchiveSources {
    val entries = mutableListOf<ArchiveSource>()
    val skipped = mutableListOf<FailedItem>()
    targetFiles.map(::File).forEach { root ->
        root.localTreeTopDown().forEach { entry ->
            when (entry.kind) {
                LocalTreeEntryKind.LINK -> skipped += unsupportedLinkUnder(root, entry.file)
                LocalTreeEntryKind.UNLISTED_DIRECTORY -> skipped += unlistedFolderUnder(root, entry.file)
                LocalTreeEntryKind.DIRECTORY, LocalTreeEntryKind.FILE -> entries += sourceOf(root, entry)
            }
        }
    }
    return CollectedArchiveSources(entries, skipped)
}

private fun sourceOf(root: File, entry: LocalTreeEntry): ArchiveSource {
    val file = entry.file
    val name = entryNameOf(root, file)
    return if (entry.kind == LocalTreeEntryKind.DIRECTORY) ArchiveSource.Folder(name) else ArchiveSource.Regular(name, file, file.length())
}

private fun entryNameOf(root: File, file: File): String {
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return base.slashRelativePathOf(file.absoluteFile)
}
