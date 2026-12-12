package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.model.FailureReason

/**
 * 원격 목록이 알려준 것 하나. 해석하지 못한 줄도 버리지 않고 담는다 — 버리면 목록에서 항목이 말없이 빠져, 폴더 다운로드가 빠뜨린 채 성공으로 끝난다(#255).
 */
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

    /** 무엇인지 모르므로 그 줄이 나온 디렉터리 안을 차지한 것으로 본다. */
    data class Unreadable(val dirPath: FtpUri, val line: String, val cause: Cause) : ListedItem {
        /**
         * 이름 대신 보여 줄 받은 줄. 이름을 모르므로 줄 자체로 어느 항목인지 알아보게 한다(#347).
         * 빈 줄·공백뿐인 줄은 [BLANK_LINE_LABEL]로 보인다 — 비워 두면 실패 이름이 줄이 나온 폴더 자신을 가리킨다.
         */
        val shownLine: String get() = line.trim().ifEmpty { BLANK_LINE_LABEL }

        val failureReason: FailureReason get() = when (cause) {
            Cause.UNINTERPRETABLE -> FailureReason.UnreadableListingEntry(shownLine)
            Cause.UNDECODABLE -> FailureReason.UndecodableListingEntry(shownLine)
        }

        override val locationPath: FtpUri get() = dirPath
        override val occupiedPath: FtpUri get() = FtpUri(dirPath.childPrefix)
        override fun failureName(rootPath: FtpUri): String =
            dirPath.relativeTo(rootPath).let { dir -> if (dir.isEmpty()) shownLine else "$dir/$shownLine" }

        enum class Cause {
            UNINTERPRETABLE,
            UNDECODABLE
        }

        companion object {
            const val BLANK_LINE_LABEL = "(빈 줄)"
        }
    }
}
