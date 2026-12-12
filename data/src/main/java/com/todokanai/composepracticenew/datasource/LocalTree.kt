package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

internal enum class LocalEntryKind {
    DIRECTORY,
    LINK,
    FILE
}

internal val File.entryKind: LocalEntryKind
    get() = when {
        Files.isSymbolicLink(toPath()) -> LocalEntryKind.LINK
        Files.isDirectory(toPath(), LinkOption.NOFOLLOW_LINKS) -> LocalEntryKind.DIRECTORY
        else -> LocalEntryKind.FILE
    }

/**
 * 트리 순회가 내놓은 항목의 종류. [LocalEntryKind]에 순회가 안을 나열하지 못한 폴더를 더한 것이다 —
 * 순회 결과만 보는 쪽이 빈 폴더와 읽지 못한 폴더를 구분할 수 있도록(#422).
 * @param entryKind 나열 결과와 무관한 항목 자신의 종류
 */
internal enum class LocalTreeEntryKind(val entryKind: LocalEntryKind) {
    DIRECTORY(LocalEntryKind.DIRECTORY),
    UNLISTED_DIRECTORY(LocalEntryKind.DIRECTORY),
    LINK(LocalEntryKind.LINK),
    FILE(LocalEntryKind.FILE)
}

internal class LocalTreeEntry(val file: File, val kind: LocalTreeEntryKind)

internal fun File.localTreeTopDown(): Sequence<LocalTreeEntry> = sequence { visitTree(this@localTreeTopDown, topDown = true) }

internal fun File.localTreeBottomUp(): Sequence<LocalTreeEntry> = sequence { visitTree(this@localTreeBottomUp, topDown = false) }

private suspend fun SequenceScope<LocalTreeEntry>.visitTree(file: File, topDown: Boolean) {
    val kind = file.entryKind
    val children = if (kind == LocalEntryKind.DIRECTORY) file.listFiles() else null
    val entry = LocalTreeEntry(file, treeKindOf(kind, listed = children != null))
    if (topDown) yield(entry)
    children?.forEach { visitTree(it, topDown) }
    if (!topDown) yield(entry)
}

private fun treeKindOf(kind: LocalEntryKind, listed: Boolean): LocalTreeEntryKind = when (kind) {
    LocalEntryKind.DIRECTORY -> if (listed) LocalTreeEntryKind.DIRECTORY else LocalTreeEntryKind.UNLISTED_DIRECTORY
    LocalEntryKind.LINK -> LocalTreeEntryKind.LINK
    LocalEntryKind.FILE -> LocalTreeEntryKind.FILE
}

internal fun unsupportedLinkUnder(root: File, link: File): FailedItem = failedItemUnder(root, link, FailureReason.UnsupportedLink())

internal fun unlistedFolderUnder(root: File, folder: File): FailedItem = failedItemUnder(root, folder, FailureReason.FolderUnreadable())

private fun failedItemUnder(root: File, file: File, reason: FailureReason): FailedItem {
    // 부모가 없는 경우는 파일시스템 루트를 선택한 것뿐이므로 루트 자신을 기준으로 한다
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return FailedItem(base.slashRelativePathOf(file.absoluteFile), reason)
}
