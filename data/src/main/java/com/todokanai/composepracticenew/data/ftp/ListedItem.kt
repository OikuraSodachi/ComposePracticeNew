package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.model.FailureReason

internal sealed interface ListedItem {

    val locationPath: FtpUri

    val occupiedPath: FtpUri

    val isDirectoryEntry: Boolean get() = this is Entry && entry.isDirectory

    val progressName: String get() = when (this) {
        is Entry -> entry.name
        is Unreadable -> shownLine
    }

    fun failureName(rootPath: FtpUri): String

    data class Entry(val entry: FileEntry) : ListedItem {
        override val locationPath: FtpUri get() = FtpUri(entry.path)
        override val occupiedPath: FtpUri get() = locationPath
        override fun failureName(rootPath: FtpUri): String = locationPath.relativeTo(rootPath)
    }

    data class Unreadable(val dirPath: FtpUri, val line: String, val cause: Cause) : ListedItem {
        val shownLine: String get() = line.trim().ifEmpty { BLANK_LINE_LABEL }

        val failureReason: FailureReason get() = when (cause) {
            Cause.UNINTERPRETABLE -> FailureReason.UnreadableListingEntry(shownLine)
            Cause.UNDECODABLE -> FailureReason.UndecodableListingEntry(shownLine)
            Cause.UNUSABLE_NAME -> FailureReason.UnusableListingEntryName(shownLine)
            Cause.DUPLICATED_PATH -> FailureReason.DuplicatedListingEntry(shownLine)
        }

        override val locationPath: FtpUri get() = dirPath
        override val occupiedPath: FtpUri get() = FtpUri(dirPath.childPrefix)
        override fun failureName(rootPath: FtpUri): String =
            dirPath.relativeTo(rootPath).let { dir -> if (dir.isEmpty()) shownLine else "$dir/$shownLine" }

        enum class Cause {
            UNINTERPRETABLE,
            UNDECODABLE,
            UNUSABLE_NAME,
            DUPLICATED_PATH
        }

        companion object {
            const val BLANK_LINE_LABEL = "(빈 줄)"
        }
    }
}
