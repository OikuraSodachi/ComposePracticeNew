package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File

internal class CollectedArchiveSources(val entries: List<ArchiveSource>, val skipped: List<FailedItem>) {

    fun skippingRefused(refusalOf: (ArchiveSource) -> FailureReason?): CollectedArchiveSources {
        val judged = entries.map { it to refusalOf(it) }
        val accepted = judged.mapNotNull { (entry, refusal) -> entry.takeIf { refusal == null } }
        val refused = judged.mapNotNull { (entry, refusal) -> refusal?.let { FailedItem(entry.name, it) } }
        return CollectedArchiveSources(accepted, skipped + refused)
    }
}

internal fun collectArchiveSources(targetFiles: Collection<String>): CollectedArchiveSources {
    val entries = mutableListOf<ArchiveSource>()
    val skipped = mutableListOf<FailedItem>()
    targetFiles.map(::File).forEach { root ->
        root.localTreeTopDown().forEach { entry ->
            when (val kind = entry.kind) {
                LocalTreeEntryKind.Link -> skipped += unsupportedLinkUnder(root, entry.file)
                is LocalTreeEntryKind.UnlistedDirectory -> skipped += unlistedFolderUnder(root, entry.file, kind)
                LocalTreeEntryKind.Directory, LocalTreeEntryKind.RegularFile -> entries += sourceOf(root, entry)
            }
        }
    }
    return CollectedArchiveSources(entries, skipped)
}

private fun sourceOf(root: File, entry: LocalTreeEntry): ArchiveSource {
    val file = entry.file
    val name = entryNameOf(root, file)
    return if (entry.kind == LocalTreeEntryKind.Directory) ArchiveSource.Folder(name) else ArchiveSource.Regular(name, file, file.length())
}

private fun entryNameOf(root: File, file: File): String {
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return base.slashRelativePathOf(file.absoluteFile)
}
