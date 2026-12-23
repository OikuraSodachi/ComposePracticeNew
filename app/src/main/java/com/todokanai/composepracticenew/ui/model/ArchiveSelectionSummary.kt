package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.FileNameParts
import java.text.DateFormat

const val ARCHIVE_FOLDER_SEPARATOR = " › "

fun archiveSelectionSummaryOf(entries: List<ArchiveEntry>, archiveName: String, folderNames: List<String>): SelectionSummary {
    val size = SizeInfo.Loading
    val single = entries.singleOrNull() ?: return SelectionSummary.Multiple(count = entries.size, size = size)
    return SelectionSummary.Single(
        name = single.name,
        location = archiveLocationOf(archiveName, folderNames),
        attributes = AttributesInfo.Known(kind = kindOf(single), lastModified = single.lastModifiedMillis?.let(DateFormat.getDateTimeInstance()::format)),
        size = size,
        childCount = childCountOf(single)
    )
}

private fun archiveLocationOf(archiveName: String, folderNames: List<String>): String =
    (listOf(archiveName) + folderNames).joinToString(separator = ARCHIVE_FOLDER_SEPARATOR)

private fun kindOf(entry: ArchiveEntry): ItemKind = when (entry) {
    is ArchiveEntry.Folder -> ItemKind.Folder
    is ArchiveEntry.File -> ItemKind.File(FileNameParts.extensionOf(entry.name))
    is ArchiveEntry.Link -> ItemKind.Link
    is ArchiveEntry.UnsafePath -> ItemKind.UnsafePath
}

private fun childCountOf(entry: ArchiveEntry): ChildCountInfo? = when (entry) {
    is ArchiveEntry.Folder -> ChildCountInfo.Known(entry.contents.entries.size)
    is ArchiveEntry.File, is ArchiveEntry.Link, is ArchiveEntry.UnsafePath -> null
}
