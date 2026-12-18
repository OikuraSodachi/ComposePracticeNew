package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import java.text.DateFormat

data class ArchiveEntryRow(
    val name: String,
    val kind: ArchiveEntryRowKind,
    val size: String,
    val lastModified: String,
    val key: ArchiveEntryKey,
) {
    val fileType: FileType = FileType.of(name, kind == ArchiveEntryRowKind.FOLDER)

    val isHidden: Boolean = FileNameParts.isHidden(name)

    companion object {
        fun fromList(entries: List<ArchiveEntry>): List<ArchiveEntryRow> {
            val dateFormat = DateFormat.getDateTimeInstance()
            return entries.map { entry ->
                ArchiveEntryRow(
                    name = entry.name,
                    kind = kindOf(entry),
                    size = entry.sizeBytes?.let(::readableFileSize_td) ?: "",
                    lastModified = entry.lastModifiedMillis?.let(dateFormat::format) ?: "",
                    key = entry.key,
                )
            }
        }

        private fun kindOf(entry: ArchiveEntry): ArchiveEntryRowKind = when (entry) {
            is ArchiveEntry.Folder -> ArchiveEntryRowKind.FOLDER
            is ArchiveEntry.File -> if (entry.isEncrypted) ArchiveEntryRowKind.ENCRYPTED_FILE else ArchiveEntryRowKind.FILE
            is ArchiveEntry.Link -> ArchiveEntryRowKind.LINK
            is ArchiveEntry.UnsafePath -> ArchiveEntryRowKind.UNSAFE_PATH
        }
    }
}

enum class ArchiveEntryRowKind {
    FOLDER,
    FILE,
    ENCRYPTED_FILE,
    LINK,
    UNSAFE_PATH,
}
